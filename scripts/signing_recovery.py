"""One-time release signing backup, encrypted for a locally generated RSA key."""
import argparse
import base64
import getpass
import json
import os
import sys
from pathlib import Path

from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import padding, rsa
from cryptography.hazmat.primitives.ciphers.aead import AESGCM

AAD = b"LTPO-X-COS signing backup v1"
SECRET_NAMES = ("RELEASE_KEYSTORE_BASE64", "RELEASE_KEYSTORE_PASSWORD",
                "RELEASE_KEY_ALIAS", "RELEASE_KEY_PASSWORD")

def signing_dir():
    if os.name == 'nt':
        return Path(os.environ.get('LOCALAPPDATA', str(Path.home() / 'AppData' / 'Local'))) / 'LTPO-X-COS' / 'signing'
    return Path.home() / '.local' / 'share' / 'LTPO-X-COS' / 'signing'

def b64(data):
    return base64.b64encode(data).decode('ascii')

def unb64(value):
    return base64.b64decode(value, validate=True)

def oaep():
    return padding.OAEP(mgf=padding.MGF1(hashes.SHA256()), algorithm=hashes.SHA256(), label=AAD)

def encrypt_bundle(public_text, secrets):
    public = serialization.load_der_public_key(unb64(public_text.strip()))
    if not isinstance(public, rsa.RSAPublicKey) or public.key_size < 3072:
        raise ValueError('Expected an RSA public key of at least 3072 bits')
    if any(not secrets.get(name) for name in SECRET_NAMES):
        raise ValueError('Required signing credentials missing')
    # Accept GitHub secrets containing line-wrapped base64; normalize before validating.
    secrets = dict(secrets)
    secrets[SECRET_NAMES[0]] = ''.join(secrets[SECRET_NAMES[0]].split())
    if not unb64(secrets[SECRET_NAMES[0]]):
        raise ValueError('Empty keystore')
    key = AESGCM.generate_key(bit_length=256)
    nonce = os.urandom(12)
    ciphertext = AESGCM(key).encrypt(nonce, json.dumps(secrets).encode('utf-8'), AAD)
    return json.dumps({'version': 1, 'wrapped_key': b64(public.encrypt(key, oaep())),
                       'nonce': b64(nonce), 'ciphertext': b64(ciphertext)})

def decrypt_bundle(private_pem, password, envelope):
    private = serialization.load_pem_private_key(private_pem, password=password)
    data = json.loads(envelope)
    if data['version'] != 1:
        raise ValueError('Unsupported recovery bundle version')
    key = private.decrypt(unb64(data['wrapped_key']), oaep())
    plain = AESGCM(key).decrypt(unb64(data['nonce']), unb64(data['ciphertext']), AAD)
    result = json.loads(plain)
    if any(not isinstance(result.get(name), str) or not result[name] for name in SECRET_NAMES):
        raise ValueError('Incomplete signing bundle')
    if not unb64(result[SECRET_NAMES[0]]):
        raise ValueError('Empty keystore')
    return result

def init(directory):
    directory.mkdir(mode=0o700, parents=True, exist_ok=True)
    private_path = directory / 'recovery-private.pem'
    public_path = directory / 'recovery-public.txt'
    if private_path.exists() or public_path.exists():
        raise SystemExit('Recovery key already exists; refusing to overwrite it.')
    password = getpass.getpass('Choose a recovery-key passphrase: ')
    if len(password) < 12 or password != getpass.getpass('Repeat passphrase: '):
        raise SystemExit('Use a matching passphrase of at least 12 characters.')
    private = rsa.generate_private_key(public_exponent=65537, key_size=3072)
    pem = private.private_bytes(serialization.Encoding.PEM, serialization.PrivateFormat.PKCS8,
                                serialization.BestAvailableEncryption(password.encode('utf-8')))
    fd = os.open(private_path, os.O_CREAT | os.O_EXCL | os.O_WRONLY, 0o600)
    with os.fdopen(fd, 'wb') as f:
        f.write(pem)
    with public_path.open('x', encoding='ascii') as f:
        f.write(b64(private.public_key().public_bytes(serialization.Encoding.DER,
                                                      serialization.PublicFormat.SubjectPublicKeyInfo)))
    print('Public key to paste into GitHub:', public_path)
    print('Keep the private key and passphrase on your PC; do not upload them.')

def main():
    p = argparse.ArgumentParser(description=__doc__)
    sub = p.add_subparsers(dest='command', required=True)
    i = sub.add_parser('init'); i.add_argument('--directory', type=Path, default=signing_dir())
    e = sub.add_parser('encrypt'); e.add_argument('--output', type=Path, required=True)
    c = sub.add_parser('check'); c.add_argument('--directory', type=Path, default=signing_dir())
    args = p.parse_args()
    if args.command == 'init':
        init(args.directory)
    elif args.command == 'encrypt':
        try:
            envelope = encrypt_bundle(os.environ['RECOVERY_PUBLIC_KEY'], {n: os.environ[n] for n in SECRET_NAMES})
            args.output.parent.mkdir(parents=True, exist_ok=True)
            with args.output.open('x', encoding='ascii') as f:
                f.write(envelope)
        except Exception:
            # Never include secret-bearing inputs or exception details in CI logs.
            raise SystemExit('Signing backup encryption failed. Check key and required secrets.') from None
    else:
        try:
            decrypt_bundle((args.directory / 'recovery-private.pem').read_bytes(),
                           getpass.getpass('Recovery-key passphrase: ').encode('utf-8'),
                           (args.directory / 'signing-backup.json').read_text(encoding='ascii'))
        except Exception:
            raise SystemExit('Could not decrypt signing backup; check file and passphrase.') from None
        print('Encrypted signing backup is readable. No plaintext files created.')

if __name__ == '__main__':
    main()
