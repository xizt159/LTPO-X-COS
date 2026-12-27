package com.ltpoxcos;
public class DiagnosticExportFormatTest {
 public static void main(String[] args) {
  String raw="ready=true,ids={144=4, 165=7},animation={thermalKnown:true,thermalMax:Infinity},rateStatus{capReason=app/default;resolvedRenderMax=165.0;adaptivePicker=variable, candidate 60 Hz (ID 2);method=updateVoteLocked(int,Vote)}";
  String expected="ready=true\n\nids={\n  144=4\n  165=7\n}\n\nanimation={\n  thermalKnown:true\n  thermalMax:Infinity\n}\n\nrateStatus{\n  capReason=app/default\n  resolvedRenderMax=165.0\n  adaptivePicker=variable, candidate 60 Hz (ID 2)\n  method=updateVoteLocked(int,Vote)\n}";
  String actual=DiagnosticExportFormat.format(raw);
  if(!actual.equals(expected)) throw new AssertionError(actual);
  System.out.println("PASS diagnostic formatting");
 }
}
