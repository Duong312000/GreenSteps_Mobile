package com.greensteps.mobile.domain;
import org.junit.Test;
import static org.junit.Assert.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

public class TripDocumentRulesTest {
 @Test public void magicAndDeclaredMimeMustAgree() throws Exception {
  File f=File.createTempFile("trip-doc-fixture",".part");
  try {
   Files.write(f.toPath(),"%PDF-1.4\nsynthetic only\n%%EOF".getBytes(StandardCharsets.US_ASCII));
   assertEquals(TripDocumentRules.Kind.PDF,TripDocumentRules.inspect(f,"application/pdf"));
   assertEquals(TripDocumentRules.Kind.PDF,TripDocumentRules.inspect(f,null));
   assertThrows(IOException.class,()->TripDocumentRules.inspect(f,"image/jpeg"));
   Files.write(f.toPath(),"%PDF-1.4\nincomplete".getBytes(StandardCharsets.US_ASCII));
   assertThrows(IOException.class,()->TripDocumentRules.inspect(f,"application/pdf"));
   Files.write(f.toPath(),"fake.exe payload".getBytes(StandardCharsets.US_ASCII));
   assertThrows(IOException.class,()->TripDocumentRules.inspect(f,"application/pdf"));
  } finally {f.delete();}
 }
 @Test public void unsafeNameNeverControlsPathAndUsesDetectedExtension(){
  String name=TripDocumentRules.safeName("../../hello\\evil.png",TripDocumentRules.Kind.PDF);
  assertTrue(name.endsWith(".pdf"));assertFalse(name.contains("/"));assertFalse(name.contains("\\"));assertFalse(name.startsWith("."));
  assertEquals("Tai lieu.png",TripDocumentRules.safeName("...",TripDocumentRules.Kind.PNG));
  assertTrue(TripDocumentRules.safeName("a".repeat(200),TripDocumentRules.Kind.JPEG).length()<60);
 }
 @Test public void copyEnforcesActualByteCountAndCancellation() throws Exception {
  assertThrows(IOException.class,()->TripDocumentRules.copy(new ByteArrayInputStream(new byte[9]),new ByteArrayOutputStream(),8,()->true));
  assertThrows(IOException.class,()->TripDocumentRules.copy(new ByteArrayInputStream(new byte[8]),new ByteArrayOutputStream(),8,()->false));
  assertEquals(8,TripDocumentRules.copy(new ByteArrayInputStream(new byte[8]),new ByteArrayOutputStream(),8,()->true));
 }
}
