package app.nocturne.books;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
public class Teacher {
 static void wave(Path path,float[] a)throws IOException {
  float peak=0;double sum=0;for(float x:a){peak=Math.max(peak,Math.abs(x));sum+=x*x;}
  float gain=(float)Math.min(.92/peak,.14/Math.sqrt(sum/a.length));gain=Math.min(gain,4f);
  ByteBuffer b=ByteBuffer.allocate(44+a.length*2).order(ByteOrder.LITTLE_ENDIAN);
  b.put("RIFF".getBytes()).putInt(36+a.length*2).put("WAVEfmt ".getBytes()).putInt(16).putShort((short)1).putShort((short)1).putInt(24000).putInt(48000).putShort((short)2).putShort((short)16).put("data".getBytes()).putInt(a.length*2);
  for(float x:a)b.putShort((short)Math.round(Math.max(-.99f,Math.min(.99f,x*gain))*32767));
  Path tmp=Path.of(path.toString()+".tmp");Files.write(tmp,b.array());Files.move(tmp,path,StandardCopyOption.REPLACE_EXISTING);
 }
 public static void main(String[]args)throws Exception{
  int slot=args.length==0?5:Integer.parseInt(args[0]);Path root=Path.of(args.length>1?args[1]:"lite/teacher");
  try(ChatterCore engine=new ChatterCore(new File("chatterpack"),3)){
   for(String line:Files.readAllLines(root.resolve("prompts.tsv"))){
    String[] p=line.split("\\t",2);if(p.length!=2)continue;
    Path dest=root.resolve(p[0].startsWith("h")?"holdout":"wav").resolve(p[0]+".wav");
    if(Files.isRegularFile(dest))continue;
    long t=System.nanoTime();
    try{float[] a=engine.render(slot,p[1],false);wave(dest,a);System.out.printf("OK %s %.2f s audio, %.2f s wall%n",p[0],a.length/24000.,(System.nanoTime()-t)/1e9);}
    catch (InterruptedIOException e){throw e;}
    catch(Exception e){System.out.println("REJECT "+p[0]+" "+e.getClass().getSimpleName()+" "+e.getMessage());}
   }
  }
 }
}
