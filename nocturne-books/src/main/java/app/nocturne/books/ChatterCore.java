package app.nocturne.books;

import ai.onnxruntime.*;
import java.io.*;
import java.nio.*;
import java.nio.file.Files;
import java.util.*;

/** Local reference-conditioned Chatterbox. This does not invoke Silero or perform voice conversion. */
final class ChatterCore implements AutoCloseable {
    private static final int HIDDEN=1024, VOCAB=8194, LAYERS=30;
    private static final long START=6561, STOP=6562;
    private final OrtEnvironment env=OrtEnvironment.getEnvironment();
    private OrtSession embed,lm,decoder;
    private final File root;
    private final ChatterTokenizer tokenizer;
    private final VoicePrompt[] prompts=new VoicePrompt[6];
    private final int threads;
    private final java.util.function.Consumer<String> trace;
    private static final class VoicePrompt {
        final int rows,featRows;
        final float[] cond,voice,feat;
        final long[] prefix;
        VoicePrompt(File p)throws IOException {
            byte[] raw=Files.readAllBytes(p.toPath());
            if(raw.length<16||raw.length>2_000_000)throw new IOException("Invalid speaker prompt");
            ByteBuffer b=ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);
            if(b.getInt()!=0x3142434e)throw new IOException("Invalid prompt magic");
            rows=b.getInt();int tokens=b.getInt();featRows=b.getInt();
            if(rows<1||rows>256||tokens<1||tokens>512||featRows<1||featRows>2000)throw new IOException("Invalid prompt dimensions");
            if(raw.length!=16+4*rows*HIDDEN+8*tokens+4*192+4*featRows*80)throw new IOException("Incomplete speaker prompt");
            cond=readFloat(b,rows*HIDDEN);prefix=new long[tokens];
            for(int i=0;i<tokens;i++){prefix[i]=b.getLong();if(prefix[i]<0||prefix[i]>=6561)throw new IOException("Invalid reference codec token");}
            voice=readFloat(b,192);feat=readFloat(b,featRows*80);
        }
        private static float[] readFloat(ByteBuffer b,int n)throws IOException{
            float[] a=new float[n];for(int i=0;i<n;i++){a[i]=b.getFloat();if(!Float.isFinite(a[i]))throw new IOException("Non-finite prompt");}return a;
        }
    }
    ChatterCore(File root,int threads)throws Exception{this(root,threads,message->{});}
    ChatterCore(File root,int threads,java.util.function.Consumer<String> trace)throws Exception{
        this.trace=trace;
        long began=System.nanoTime();
        this.root=root;this.threads=Math.max(1,Math.min(4,threads));
        tokenizer=new ChatterTokenizer(new File(root,"tokenizer.json"));
        for(int i=0;i<6;i++)prompts[i]=new VoicePrompt(new File(root,"slot"+i+".bin"));
        try {
            embed=open("embed_tokens.onnx",OrtSession.SessionOptions.OptLevel.BASIC_OPT);
            trace.accept("embed opened ms="+(System.nanoTime()-began)/1000000);
            lm=open("language_model_q4.onnx",OrtSession.SessionOptions.OptLevel.BASIC_OPT);
            trace.accept("lm opened ms="+(System.nanoTime()-began)/1000000);
            if(lm.getInputNames().size()!=2+LAYERS*2||lm.getOutputNames().size()!=1+LAYERS*2)throw new IOException("Unexpected Chatterbox LM graph");
        }catch(Exception|LinkageError e){close();throw e;}
    }
    private OrtSession open(String name,OrtSession.SessionOptions.OptLevel optimization)throws OrtException{
        try(OrtSession.SessionOptions opts=new OrtSession.SessionOptions()){
            opts.setIntraOpNumThreads(threads);opts.setInterOpNumThreads(1);
            opts.setMemoryPatternOptimization(false);
            opts.setOptimizationLevel(optimization);
            return env.createSession(new File(root,name).getAbsolutePath(),opts);
        }
    }
    private OnnxTensor f(float[] data,long... shape)throws OrtException{
        return OnnxTensor.createTensor(env,FloatBuffer.wrap(data),shape);
    }
    private OnnxTensor l(long[] data,long... shape)throws OrtException{
        return OnnxTensor.createTensor(env,LongBuffer.wrap(data),shape);
    }
    private static Map<String,OnnxTensor> feed(String a,OnnxTensor x,String b,OnnxTensor y,String c,OnnxTensor z){
        Map<String,OnnxTensor> m=new HashMap<>();m.put(a,x);m.put(b,y);m.put(c,z);return m;
    }
    private static OnnxTensor get(OrtSession.Result r,String name)throws IOException{
        OnnxValue v=r.get(name).orElseThrow(()->new IOException("Missing output: "+name));
        if(!(v instanceof OnnxTensor))throw new IOException("Unexpected tensor");
        return (OnnxTensor)v;
    }
    private static void interrupt()throws InterruptedIOException{
        if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Chatterbox cancelled");
    }
    private static final class DecodeFailure extends IOException {
        DecodeFailure(String message){super(message);}
    }
    long[] codec(int slot,String text,boolean english)throws Exception {
        try {return codecAttempt(slot,text,english,false);}
        catch(DecodeFailure first) {
            interrupt();
            trace.accept("codec retry slot="+slot+" reason="+first.getMessage());
            return codecAttempt(slot,text,english,true);
        }
    }
    // The first pass remains identical for existing successful voices. A second
    // bounded pass uses the original model, same text and reference, with
    // deterministic min-p sampling to escape greedy repetition/non-termination.
    private long[] codecAttempt(int slot,String text,boolean english,boolean sample)throws Exception{
        if(slot<0||slot>=6)throw new IOException("Profile unavailable");
        interrupt();VoicePrompt p=prompts[slot];
        long began=System.nanoTime();
        long[] ids=tokenizer.encode(text,english);
        trace.accept("codec start slot="+slot+" textTokens="+ids.length+" sampled="+sample);
        Random rng=new Random(0x43484154L ^ ((long)slot<<32) ^ text.hashCode());
        if(ids.length<7||ids.length>900)throw new IOException("Invalid Chatterbox text length");
        long[] pos=new long[ids.length];for(int i=0;i<ids.length;i++)pos[i]=ids[i]>=START?0:i-1;
        // Dynamic limit prevents silently dropping the ending of a long phrase.
        int cap=Math.max(180,Math.min(700,ids.length*5+60));
        ArrayList<Long> tokens=new ArrayList<>();tokens.add(START);
        boolean[] seen=new boolean[VOCAB];seen[(int)START]=true;
        OrtSession.Result past=null;int contextLength=0;
        OnnxTensor empty=f(new float[0],1,16,0,64);
        try {
            for(int step=0;step<cap;step++){
                interrupt();int token;
                if(step%20==0)trace.accept("codec slot="+slot+" step="+step+" ms="+(System.nanoTime()-began)/1000000);
                try(OnnxTensor id=l(ids,1,ids.length);OnnxTensor position=l(pos,1,pos.length);
                    OnnxTensor expressive=f(new float[]{.5f},1);
                    OrtSession.Result e=embed.run(feed("input_ids",id,"position_ids",position,"exaggeration",expressive))){
                    OnnxTensor h=get(e,"inputs_embeds"),first=null;
                    try {
                        if(step==0){
                            FloatBuffer hb=h.getFloatBuffer();float[] joined=new float[p.cond.length+hb.remaining()];
                            System.arraycopy(p.cond,0,joined,0,p.cond.length);hb.get(joined,p.cond.length,hb.remaining());
                            contextLength=p.rows+ids.length;first=f(joined,1,contextLength,HIDDEN);h=first;
                        }
                        long[] mask=new long[contextLength+step];Arrays.fill(mask,1L);
                        try(OnnxTensor att=l(mask,1,mask.length)){
                            Map<String,OnnxTensor> feed=new HashMap<>();
                            feed.put("inputs_embeds",h);feed.put("attention_mask",att);
                            for(int k=0;k<LAYERS;k++)for(String part:new String[]{"key","value"})
                                feed.put("past_key_values."+k+"."+part,past==null?empty:get(past,"present."+k+"."+part));
                            OrtSession.Result next=lm.run(feed);
                            if(past!=null)past.close();
                            past=next;
                            FloatBuffer logits=get(past,"logits").getFloatBuffer();
                            if(logits.remaining()<VOCAB||logits.remaining()%VOCAB!=0)throw new IOException("Malformed logits");
                            int from=logits.limit()-VOCAB;float best=Float.NEGATIVE_INFINITY;token=-1;
                            float[] scores=sample?new float[VOCAB]:null;
                            if(sample)Arrays.fill(scores,Float.NEGATIVE_INFINITY);
                            float penalty=sample?1.6f:1.2f;
                            for(int i=0;i<VOCAB;i++){
                                if(sample && (i==START || i>STOP))continue;
                                float value=logits.get(from+i);
                                if(seen[i])value=value<0?value*penalty:value/penalty;
                                if(sample)scores[i]=value;
                                if(value>best){best=value;token=i;}
                            }
                            if(token<0||!Float.isFinite(best))throw new DecodeFailure("No valid Chatterbox token");
                            if(sample){
                                // Relative min-p=.05 at temperature=.8, inspired by
                                // the upstream model's inference defaults; no forced EOS.
                                double threshold=best+0.8*Math.log(.05), mass=0;
                                for(float v:scores)if(Float.isFinite(v)&&v>=threshold)mass+=Math.exp((v-best)/.8);
                                if(mass>0&&Double.isFinite(mass)){
                                    double draw=rng.nextDouble()*mass;
                                    for(int i=0;i<scores.length;i++)if(Float.isFinite(scores[i])&&scores[i]>=threshold){
                                        draw-=Math.exp((scores[i]-best)/.8);
                                        if(draw<=0){token=i;break;}
                                    }
                                }
                            }
                        }
                    }finally{if(first!=null)first.close();}
                }
                if(token==STOP){
                    if(tokens.size()<=2)throw new DecodeFailure("Chatterbox ended too early");
                    long[] answer=new long[tokens.size()-1];for(int i=1;i<tokens.size();i++)answer[i-1]=tokens.get(i);
                    trace.accept("codec complete slot="+slot+" tokens="+answer.length+" ms="+(System.nanoTime()-began)/1000000);
                    return answer;
                }
                if(token>=START)throw new DecodeFailure("Unexpected speech token "+token);
                tokens.add((long)token);seen[token]=true;
                ids=new long[]{token};pos=new long[]{step+1};
            }
            throw new DecodeFailure("Chatterbox phrase exceeded codec token limit; ending not discarded");
        }finally{empty.close();if(past!=null)past.close();}
    }
    float[] render(int slot,String text,boolean english)throws Exception{
        long[] codes=codec(slot,text,english);interrupt();
        long began=System.nanoTime();
        VoicePrompt p=prompts[slot];
        if(decoder==null){
            boolean ort=new File(root,"decoder.ort").isFile();
            decoder=open(ort?"decoder.ort":"decoder.onnx",ort?OrtSession.SessionOptions.OptLevel.NO_OPT:OrtSession.SessionOptions.OptLevel.ALL_OPT);
            trace.accept("decoder opened ms="+(System.nanoTime()-began)/1000000);
        }
        long[] speech=new long[p.prefix.length+codes.length];System.arraycopy(p.prefix,0,speech,0,p.prefix.length);System.arraycopy(codes,0,speech,p.prefix.length,codes.length);
        try(OnnxTensor st=l(speech,1,speech.length);OnnxTensor voice=f(p.voice,1,192);
            OnnxTensor feat=f(p.feat,1,p.featRows,80);
            OrtSession.Result r=decoder.run(feed("speech_tokens",st,"speaker_embeddings",voice,"speaker_features",feat))){
            FloatBuffer b=get(r,"waveform").getFloatBuffer();
            if(b.remaining()<8000||b.remaining()>90*24000)throw new IOException("Invalid speech duration");
            float[] output=new float[b.remaining()];b.get(output);float peak=0;
            for(float x:output){if(!Float.isFinite(x))throw new IOException("Invalid waveform");peak=Math.max(peak,Math.abs(x));}
            if(peak<0.0001f)throw new IOException("Silent Chatterbox result");
            trace.accept("PCM ready slot="+slot+" samples="+output.length+" decoder ms="+(System.nanoTime()-began)/1000000);
            interrupt();return output;
        }
    }
    @Override public void close(){
        for(OrtSession s:new OrtSession[]{decoder,lm,embed})if(s!=null)try{s.close();}catch(OrtException ignored){}
        decoder=null;lm=null;embed=null;
    }
}
