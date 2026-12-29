package app.nocturne.books;

import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;

/** The pinned Chatterbox multilingual tokenizer uses Unicode Whitespace pre-tokenization
 * and a small character BPE vocabulary, not GPT byte-level tokenization. */
final class ChatterTokenizer {
    static final long START=6561, STOP=6562, EXAGGERATION=6563;
    // Android uses ICU Unicode properties by default and rejects UNICODE_CHARACTER_CLASS.
    private static final String WORD_CHARS="\\p{L}\\p{Nl}\\p{M}\\p{Nd}\\p{Pc}\\u200C\\u200D";
    private static final Pattern WORD=Pattern.compile("["+WORD_CHARS+"]+|[^"+WORD_CHARS+"\\s]+");
    private static final Pattern YO=Pattern.compile("(?<![\\p{L}])ушёл(?![\\p{L}])");
    final Map<String,Integer> vocab=new HashMap<>(), ranks=new HashMap<>(), added=new HashMap<>();
    ChatterTokenizer(File file) throws IOException, JSONException {
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try(InputStream in=new FileInputStream(file)){ byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1) {bytes.write(b,0,n); if(bytes.size()>2000000)throw new IOException("Tokenizer too large");} }
        JSONObject root=new JSONObject(new String(bytes.toByteArray(),StandardCharsets.UTF_8));
        JSONObject model=root.getJSONObject("model"), dict=model.getJSONObject("vocab");
        if(!"BPE".equals(model.getString("type")))throw new IOException("Not the Chatterbox BPE tokenizer");
        Iterator<String> it=dict.keys(); while(it.hasNext()){String k=it.next();vocab.put(k,dict.getInt(k));}
        JSONArray merges=model.getJSONArray("merges");
        for(int i=0;i<merges.length();i++){String[] parts=merges.getString(i).split(" ",2);if(parts.length==2)ranks.put(key(parts[0],parts[1]),i);}
        JSONArray tok=root.getJSONArray("added_tokens");
        for(int i=0;i<tok.length();i++){JSONObject item=tok.getJSONObject(i);added.put(item.getString("content"),item.getInt("id"));}
        if(!Integer.valueOf(716).equals(added.get("[ru]")) || !Integer.valueOf(2).equals(vocab.get("[SPACE]")))throw new IOException("Unexpected language tokenizer");
    }
    private static String key(String a,String b){return a+"\u0001"+b;}
    private void bpe(String word,List<Long> out){
        ArrayList<String> s=new ArrayList<>();
        word.codePoints().forEach(i->s.add(new String(Character.toChars(i))));
        while(s.size()>1){
            int best=Integer.MAX_VALUE;String a=null,b=null;
            for(int i=0;i+1<s.size();i++){
                Integer r=ranks.get(key(s.get(i),s.get(i+1)));
                if(r!=null&&r<best){best=r;a=s.get(i);b=s.get(i+1);}
            }
            if(a==null)break;
            for(int i=0;i+1<s.size();){
                if(a.equals(s.get(i))&&b.equals(s.get(i+1))){s.set(i,a+b);s.remove(i+1);}
                else i++;
            }
        }
        for(String t:s)out.add((long)vocab.getOrDefault(t,1));
    }
    static String plain(String text,boolean english){
        String t=text.toLowerCase(Locale.ROOT).replace("+","").replaceAll("[\\p{Z}\\s]+"," ").trim();
        // Narrow workaround verified for this word in Russian question; do not flatten all ё.
        if(!english)t=YO.matcher(t).replaceAll("ушел");
        return t;
    }
    long[] encode(String text,boolean english){
        String t=plain(text,english);ArrayList<Long> out=new ArrayList<>();
        out.add(EXAGGERATION);out.add(255L);out.add((long)added.get(english?"[en]":"[ru]"));
        String[] segments=t.split(" ",-1);
        for(int j=0;j<segments.length;j++){
            if(j>0)out.add(2L);
            Matcher m=WORD.matcher(segments[j]);
            while(m.find())bpe(m.group(),out);
        }
        out.add(0L);out.add(START);out.add(START);
        return out.stream().mapToLong(Long::longValue).toArray();
    }
}
