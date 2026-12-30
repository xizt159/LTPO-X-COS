package com.ltpoxcos;
public class DiagnosticExportFormatTest {
 public static void main(String[] args) {
  String raw="ready=true,ids={144=4, 165=7},animation={thermalKnown:true,thermalMax:Infinity},rateStatus{capReason=app/default;resolvedRenderMax=165.0;adaptivePicker=variable, candidate 60 Hz (ID 2);method=updateVoteLocked(int,Vote)}";
  String expected="ready=true\n\nids={\n  144=4\n  165=7\n}\n\nanimation={\n  thermalKnown:true\n  thermalMax:Infinity\n}\n\nrateStatus{\n  capReason=app/default\n  resolvedRenderMax=165.0\n  adaptivePicker=variable, candidate 60 Hz (ID 2)\n  method=updateVoteLocked(int,Vote)\n}";
  String actual=DiagnosticExportFormat.format(raw);
  if(!actual.equals(expected)) throw new AssertionError(actual);
  String trace = "aodDiagnostics=4,exactHooks=12/12,failures=0,features=backdrop=bound:3/3"
      + "\naodTrace=1,events=223/240,reports=5/8,counts={support-fields=1, sleep-reason=5}"
      + "\ncapture=0/3 aod=true run=false:100 fixed=false:80 partial-light=true shorten=true dark=false:40 bright=false:160"
      + "\nfollowup (same relative ms):\n142238ms hide-alarm [] fromAwake=0"
      + "\ntransitionTrace (same relative ms):\n121250ms transition-dream r=4 proc=2001 type=2"
      + "\n121251ms mask-in-start ";
  String expectedTrace = "aodDiagnostics=4\nexactHooks=12/12\nfailures=0\n\nfeatures={\n  backdrop=bound:3/3\n}"
      + "\n\naodTrace=1\nevents=223/240\nreports=5/8\n\ncounts={\n  support-fields=1\n  sleep-reason=5\n}"
      + "\n\ncapture=0/3\naod=true\nrun=false:100\nfixed=false:80\npartial-light=true\nshorten=true\ndark=false:40\nbright=false:160"
      + "\n\nfollowup (same relative ms):\n142238ms hide-alarm [] fromAwake=0"
      + "\n\ntransitionTrace (same relative ms):\n121250ms transition-dream r=4 proc=2001 type=2"
      + "\n121251ms mask-in-start ";
  String actualTrace = DiagnosticExportFormat.formatAodReport(trace);
  if (!actualTrace.equals(expectedTrace)) throw new AssertionError(actualTrace);
  String noCapture = "aodTrace=1,events=1/240,reports=1/8,counts={x=1}\n1ms event key=value";
  if (!DiagnosticExportFormat.formatAodReport(noCapture).endsWith("}\n\n1ms event key=value"))
    throw new AssertionError("Missing separation after counts");
  String spaced = "aodTrace=1,counts={}\n\nfollowup (same relative ms):\n2ms event";
  if (DiagnosticExportFormat.formatAodReport(spaced).contains("}\n\n\n"))
    throw new AssertionError("Duplicate blank line");
  String unknown = "capture=0/3 unexpected free text";
  if (!DiagnosticExportFormat.formatAodReport(unknown).equals(unknown))
    throw new AssertionError("Unknown capture format changed");
  System.out.println("PASS diagnostic formatting and AOD trace layout");
 }
}
