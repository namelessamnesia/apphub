package app.nocturne.books;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Russian dialogue cues, isolated from Android and the user's library. */
public final class Attribution {
    private Attribution() {}
    private static final char NONE='n', MAN='m', WOMAN='f';
    private static final String PAST =
        "сказал|рассказал|подсказал|спросил|переспросил|ответил|отвечал|спрашивал|говорил|прошептал|шепнул|шептал|воскликнул|продолжил|продолжал|заметил|добавил|проговорил|выдохнул|подумал|возразил|закричал|кричал|крикнул|выкрикнул|пробормотал|буркнул|промолвил|повторил|повторял|подтвердил|вздохнул|перебил|объяснил|уточнил|напомнил|позвал|прочитал|вымолвил|предложил|попросил|приказал|отметил|подхватил|проворчал|сообщил|объявил|протянул|заявил|начал|заорал|завопил|пояснил|похвалил|настаивал|велел|прошипел|заговорил|заверил|солгал|пробурчал|выговорил|вскрикнул|подтвердил|зашептал|промямлил|поддакнул|уточнял|скомандовал|провозгласил|отрезал|вставил|предупредил|закончил|договорил|продиктовал|успокоил|подытожил|поправил|приговаривал";
    private static final String REFLEX =
        "рассмеял|отозвал|улыбнул|согласил|поинтересовал|удивил|признал|поздоровал|догадал|обратил|осведомил|возмутил|усмехнул|засмеял|вмешал|задумал|извинил|обрадовал|пожаловал|воскликнул|взмолил";
    private static final String PRESENT =
        "(?:говорит|спрашивает|отвечает|кричит|шепчет|продолжает|замечает|восклицает|объясняет|добавляет|возражает|заявляет|пишет|произносит|признается|удивляется|улыбается|вспоминает|рассказывает)";
    private static final Pattern REPORT=Pattern.compile("(?<![а-яa-z])(?:(?:"+PAST+")а?|произнес(?:ла)?|(?:"+REFLEX+")(?:ся|ась))(?![а-яa-z])");
    private static final Pattern PRESENT_CUE=Pattern.compile("(?<![а-яa-z])(?:"+PRESENT+"\\s+(он|она)|(он|она)\\s+"+PRESENT+")(?![а-яa-z])");
    private static final Pattern SELF=Pattern.compile("(?<![а-яa-z])я\\s+(?:(?:не|уже|ведь|так|тогда|даже|еще|сама?|никогда|когда-то|всегда|тоже|это|сразу|просто|только|давно|здесь|очень|бы|же|раньше|чуть|сегодня|впервые)\\s+){0,3}"+
        "((?:был|мог|смог|хотел|думал|подумал|успел|видел|знал|понял|пришел|приехал|приходил|пришла|ушел|ушла|пошел|пошла|решил|ждал|любил|забыл|работал|сидел|слышал|сделал|сказал|говорил|спросил|обещал|стал|нашел|нашла|жил|взял|пытал(?:ся|ась)|остал(?:ся|ась)|вернул(?:ся|ась)|родил(?:ся|ась)|ошиб(?:ся|лась)|проснул(?:ся|ась)|устал|попал|увидел|готов|рад|должен|должна|уверен|прав|виноват|один|одна|согласен|согласна|счастлив|занят|заболел|встретил|получил|собирал(?:ся|ась)|боял(?:ся|ась)|была|могла|смогла|попросил|искал|читал|поверил|слышал|обидел(?:ся|ась)|сумел)а?)(?![а-яa-z])");
    private static String normalize(String s) {
        return s.toLowerCase(Locale.ROOT).replace('ё','е');
    }
    private static char form(String word) {
        return word.endsWith("а")||word.endsWith("лась") ? WOMAN : MAN;
    }
    public static char author(String text) {
        String textLower=normalize(text);
        Matcher matcher=REPORT.matcher(textLower);
        char result=NONE;
        while(matcher.find()) {
            char role=form(matcher.group());
            if(result!=NONE && result!=role) return NONE;
            result=role;
        }
        matcher=PRESENT_CUE.matcher(textLower);
        while(matcher.find()) {
            char role=form(matcher.group(1)!=null?matcher.group(1):matcher.group(2));
            if(result!=NONE && result!=role) return NONE;
            result=role;
        }
        return result;
    }
    public static char self(String speech) {
        String plain=normalize(speech);
        if(plain.contains("«") || plain.contains("\"")) return NONE;
        Matcher matcher=SELF.matcher(plain);
        char answer=NONE;
        while(matcher.find()) {
            char role=form(matcher.group(1));
            if(answer!=NONE && answer!=role) return NONE;
            answer=role;
        }
        return answer;
    }
    public static char lead(String s) {
        if(!s.endsWith(":"))return NONE;
        int boundary=Math.max(s.lastIndexOf('.'), Math.max(s.lastIndexOf('!'),s.lastIndexOf('?')));
        return author(s.substring(Math.max(boundary+1,s.length()-108)));
    }
}
