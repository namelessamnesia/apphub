package app.nocturne.books;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** One instance per real chapter. No profile, names or book text leave the importer. */
public final class Scene {
    private static final char N='n', F='f', M='m';
    private static final Pattern BREAK = Pattern.compile("\\s+[—–−-]\\s+");
    private static final Pattern ATTR = Pattern.compile("(?<![а-яa-z])"+Attribution.PRESENT+"(?![а-яa-z])");
    private static final Pattern WORD = Pattern.compile("[А-ЯЁа-яё]+");
    private static final Pattern LABEL = Pattern.compile("^([А-ЯЁ][А-ЯЁа-яё]{1,23}):\\s+");
    private static final Pattern QUOTE = Pattern.compile("«[^«»]++»|„[^„“”]++[“”]|“[^“”]++”|\"[^\"]++\"");
    private static final Pattern TRAIL = Pattern.compile("^[,.;:!?… ]*[—–−-] +");
    private static final String WOMEN = " она мама бабушка сестра мать дочка дочь жена тётя тетя подруга женщина девушка девочка старуха хозяйка незнакомка соседка медсестра учительница сестренка бабуля невеста королева принцесса вдова графиня анна аня ольга оля елена лена наташа наталья вера надежда любовь мария маша алёна алена ирина ира катя екатерина юлия юля соня софья дарья даша алла татьяна таня лиза елизавета нина лариса светлана света ксения валентина мэри джейн алиса изабелла эмма рейчел сара рэйчел элис маргарита ";
    private static final String MEN = " он папа дед дедушка сын сынок мальчик брат муж отец дядя друг мужчина юноша парень старик хозяин незнакомец царь король принц граф жених сосед джон том джек гарри боб дэвид джеймс генри иван ваня антон михаил миша петр петя андрей сергей сережа александр алексей максим дмитрий дима николай павел игорь олег борис роман денис костя константин лев кирилл артур виктор аркадий марк федор ";
    private static final String IGNORE = " тогда после так только как меня мне тебя ему ей ты вас нам все на к но из от оно мы они да когда кто я его ее это вдруг тут это затем ну ";
    private static final String ADVERBS = " тихо громко вдруг снова опять наконец сразу быстро медленно шепотом резко негромко печально спокойно робко весело мне ей ему меня его ее в ответ задумчиво спросонья ";
    private final Map<String, Character> known = new HashMap<>();
    private char lead=N;
    private String leadName="", cueName="";
    private static final Pattern PROPER=Pattern.compile("[А-ЯЁ][а-яё]{1,23}");
    private static final String GENERIC=" он она мама мать тетя дочка дочь сестра бабушка соседка женщина девушка девочка хозяйка незнакомка жена подруга бабуля принцесса королева вдова невеста старуха медсестра учительница дед дедушка папа отец брат сосед муж мальчик мужчина юноша сын дядя сынок старик парень хозяин незнакомец король принц граф друг вдруг потом здесь сейчас тут снова тихо очень наконец быстро медленно это не кто да ну там я ты мы они вы вот так тогда все но то еще как когда потому значит ";
    private static String name(String candidate) {
        String word=Attribution.normalize(candidate);
        return PROPER.matcher(candidate).matches() && !in(GENERIC,word) && !in(IGNORE,word) ? candidate : "";
    }
    private char last=N, earlier=N;

    public static final class Part {
        public final String text;
        public final char role;
        public final String person;
        Part(String text,char role) { this(text,role,""); }
        Part(String text,char role,String person) {
            this.text=text;
            this.role=role;
            this.person=role==N ? "" : person;
        }
    }
    private static void add(List<Part> list,String text,char role) {
        add(list,text,role,"");
    }
    private static void add(List<Part> list,String text,char role,String person) {
        String t=text.trim();
        if(!t.isEmpty())list.add(new Part(t,role,person));
    }
    private static boolean in(String list,String word) {
        return list.contains(" "+word+" ");
    }
    private static char agree(char a,char b) {
        return a==N ? b : (b==N || a==b ? a : N);
    }
    private char lookup(String name) {
        String word=Attribution.normalize(name);
        if(in(WOMEN,word))return F;
        if(in(MEN,word))return M;
        return known.containsKey(word) ? known.get(word) : N;
    }
    // Learn nominative names only adjacent to an explicit reporting verb.
    // A contradictory cue disables reuse for this name until the chapter ends.
    private char subject(String name, char observed) {
        if (name.isEmpty()) return N;
        String word=Attribution.normalize(name);
        char role=lookup(name);
        if(observed!=N && !name(name).isEmpty() &&
           !in(IGNORE,word) && !in(WOMEN,word) && !in(MEN,word) && known.size()<256) {
            known.put(word,known.containsKey(word) && role!=observed ? N : observed);
        }
        return role;
    }
    private static String neighbour(String text,boolean before) {
        Matcher m=WORD.matcher(text);
        String last="";
        while(m.find()) {
            String candidate=m.group();
            if(in(ADVERBS,Attribution.normalize(candidate))) continue;
            if(!before)return candidate;
            last=candidate;
        }
        return last;
    }
    private char cue(String text) {
        cueName="";
        String t=text.trim();
        if(t.isEmpty() || t.indexOf('«')!=-1 || t.indexOf('"')!=-1) return N;
        int i=0;
        while(i<t.length() && ",!?.;…".indexOf(t.charAt(i))<0)i++;
        // Leading adverbs and detached constructions may contain a comma.
        if(i<t.length() && t.charAt(i)!=',') t=t.substring(0,i);
        t=t.substring(0,Math.min(t.length(),108));
        String lower=Attribution.normalize(t);
        if(lower.startsWith("ты ") || lower.startsWith("вы ") || lower.startsWith("а ты "))return N;
        char past=Attribution.author(t);
        Matcher v=Attribution.REPORT.matcher(lower);
        boolean report=v.find();
        if(!report) {
            v=ATTR.matcher(lower);
            if(!v.find()) return N;
        } else if(past==N) return N;
        if(v.start()>60)return N;
        String left=neighbour(t.substring(0,v.start()),true);
        String right=neighbour(t.substring(v.end()),false);
        // Prefer "Маша сказала Ивану" / "сказала Маша", never infer from an object ending.
        String primary=left.isEmpty() || in(IGNORE,Attribution.normalize(left)) && !left.equalsIgnoreCase("я")
            ? right : left;
        char inferred=subject(primary,report ? past : N);
        if(inferred==N || past==N || past==inferred) cueName=name(primary);
        return report ? past : agree(past,inferred);
    }
    private char introduction(String s) {
        cueName="";
        if(!s.endsWith(":"))return N;
        int from=Math.max(s.lastIndexOf('.'),Math.max(s.lastIndexOf('!'),s.lastIndexOf('?')))+1;
        return cue(s.substring(Math.max(from,s.length()-108),s.length()-1));
    }
    private List<Part> dashes(String s,char intro) {
        List<Part> out=new ArrayList<>();
        Matcher sep=BREAK.matcher(s);
        int start=0;
        char continuing=N;
        String continuingName=leadName;
        while(sep.find()) {
            int end=sep.start();
            if(end<1 || ",.!?…:;»”\"".indexOf(s.charAt(end-1))<0)continue;
            int body=sep.end();
            Matcher next=BREAK.matcher(s).region(body,Math.min(s.length(),body+500));
            int stop=next.find()?next.start():s.length();
            String words=s.substring(body,Math.min(stop,body+120));
            char role=cue(words);
            if(role==N) continue;
            String speech=s.substring(start,end);
            String person=cueName;
            if(person.isEmpty() && (continuing==role || start==0 && intro==role))person=continuingName;
            add(out,speech,agree(role,start==0 ? intro : N),person);
            continuingName=person;
            add(out,s.substring(end,stop),N);
            start=stop;
            if(start==s.length())break;
            continuing=role;
            sep.region(next.end(),s.length());
        }
        if(start<s.length()) {
            String line=s.substring(start);
            char role=continuing!=N ? continuing : agree(intro,Attribution.self(line));
            add(out,line,role,continuingName);
        }
        return out;
    }
    private List<Part> quotes(String s,char intro) {
        List<Part> out=new ArrayList<>();
        Matcher quotes=QUOTE.matcher(s);
        int start=0;
        while(quotes.find()) {
            int a=quotes.start(), b=quotes.end();
            String before=s.substring(Math.max(start,a-128),a).trim();
            String after=s.substring(b,Math.min(s.length(),b+130));
            Matcher tail=TRAIL.matcher(after);
            char left=a==0?intro:introduction(before);
            String person=a==0 ? leadName : cueName;
            char right=tail.find()?cue(after.substring(tail.end()).split("[.!?…;«\"“]",2)[0]):N;
            char role=agree(left,right);
            if(right!=N && !cueName.isEmpty())person=cueName;
            if(a==0 && left==N && right==N && b+4>=s.length() && s.substring(b).matches("[.!?… ]*"))
                role=Attribution.self(s.substring(1,b-1));
            if(role==N) continue;
            add(out,s.substring(start,a),N);
            while(b<s.length() && ",.!?…".indexOf(s.charAt(b))>=0) b++;
            String q=s.substring(a,b);
            if(BREAK.matcher(q).find()) {
                String previous=leadName;
                leadName=person;
                out.addAll(dashes(q,role));
                leadName=previous;
            } else add(out,q,role,person);
            start=b;
        }
        add(out,s.substring(start),N);
        return out;
    }
    private static boolean dash(String s) {
        return s.length()>1 && "—–−-".indexOf(s.charAt(0))!=-1 && (s.charAt(0)!='-' || s.charAt(1)==' ');
    }
    private List<Part> parse(String s,char intro) {
        List<Part> out=new ArrayList<>();
        if(s.trim().isEmpty())return out;
        if(dash(s))return dashes(s,intro);
        Matcher label=LABEL.matcher(s);
        if(label.find() && lookup(label.group(1))!=N && label.end()<s.length()) {
            add(out,s.substring(0,label.end()),N);
            add(out,s.substring(label.end()),lookup(label.group(1)),name(label.group(1)));
            return out;
        }
        return quotes(s,intro);
    }
    public List<Part> split(String s,char intro) { return parse(s,intro); }

    /** A single untagged short reply between two explicitly tagged turns.
     * Only bridge A B ? B, never guess the gender from alternating punctuation alone.
     * Capitals are opt-in inferred roles. They never become evidence for later guesses. */
    public List<Part> read(String s,String following) {
        List<Part> parts=parse(s,lead);
        lead=introduction(s);
        leadName=lead==N?"":cueName;
        if(!dash(s) || parts.isEmpty()) { last=earlier=N; return parts; }
        char current=parts.get(0).role;
        if(current==N && earlier!=N && last!=N && earlier!=last && parts.size()==1 &&
           s.length()<=90 && s.matches(".*[.!?…]$") && !BREAK.matcher(s).find() &&
           !s.contains("«") && !s.contains("\"") && dash(following)) {
            Scene check=new Scene();
            List<Part> next=check.parse(following,N);
            if(next.size()>1 && next.get(0).role==last) {
                parts.set(0,new Part(s,Character.toUpperCase(earlier)));
            }
        }
        earlier=last;
        last=current;
        return parts;
    }
}
