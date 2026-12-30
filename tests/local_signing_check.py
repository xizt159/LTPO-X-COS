"""Host checks for encrypted recovery and update validation. No APK is built."""
import base64
import json
import sys
import unittest
from pathlib import Path
sys.path.insert(0, str(Path(__file__).resolve().parents[1] / 'scripts'))
from cryptography.hazmat.primitives import serialization
from cryptography.hazmat.primitives.asymmetric import rsa
from signing_recovery import encrypt_bundle, decrypt_bundle, SECRET_NAMES
from build_signed_local import cert_digests, package_version, verify_update

class SigningTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        private = rsa.generate_private_key(public_exponent=65537, key_size=3072)
        cls.password = b'test-only-password'
        cls.private = private.private_bytes(serialization.Encoding.PEM, serialization.PrivateFormat.PKCS8, serialization.BestAvailableEncryption(cls.password))
        cls.public = base64.b64encode(private.public_key().public_bytes(serialization.Encoding.DER, serialization.PublicFormat.SubjectPublicKeyInfo)).decode()
        cls.secrets = dict(zip(SECRET_NAMES, ('dGVzdC1rZXk=', 'store-test', 'alias-test', 'key-test')))
    def test_round_trip(self):
        bundle = encrypt_bundle(self.public, self.secrets)
        self.assertNotIn('store-test', bundle)
        self.assertNotIn('dGVzdC1rZXk=', bundle)
        self.assertEqual(self.secrets, decrypt_bundle(self.private, self.password, bundle))
    def test_tamper(self):
        bundle = json.loads(encrypt_bundle(self.public, self.secrets))
        data = bytearray(base64.b64decode(bundle['ciphertext'])); data[0] ^= 1
        bundle['ciphertext'] = base64.b64encode(data).decode()
        with self.assertRaises(Exception):
            decrypt_bundle(self.private, self.password, json.dumps(bundle))
    def test_wrong_password(self):
        with self.assertRaises(Exception):
            decrypt_bundle(self.private, b'wrong', encrypt_bundle(self.public, self.secrets))
    def test_missing_secret(self):
        with self.assertRaises(ValueError):
            encrypt_bundle(self.public, {})
    def test_certificate_and_package(self):
        digest = 'A' * 64
        self.assertEqual({'a' * 64}, cert_digests('Signer #1 certificate SHA-256 digest: ' + digest + '\n'))
        self.assertEqual(('com.ltpoxcos', 1001000), package_version("package: name='com.ltpoxcos' versionCode='1001000' versionName='1.1.0'"))
        with self.assertRaises(ValueError):
            cert_digests('no verified signer')
    def test_update_gate(self):
        old = ('com.ltpoxcos', 1001000, {'a'})
        verify_update(old, old)
        verify_update(old, ('com.ltpoxcos', 1001001, {'a'}))
        for candidate in [('other', 1001000, {'a'}), ('com.ltpoxcos', 1000999, {'a'}), ('com.ltpoxcos', 1001000, {'b'})]:
            with self.assertRaises(ValueError):
                verify_update(old, candidate)

if __name__ == '__main__': unittest.main()
