package io.github.l0stbyte001.screenscope;

import java.net.URI;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Local, conservative detection only. Values are never logged, opened or copied by the detector. */
final class TextIntel {
    enum Kind {
        EMAIL(0xff23653d), PHONE(0xff895014), OTP(0xff653a9e), LINK(0xff1556aa);
        final int badgeColor;
        Kind(int color) { badgeColor=color; }
    }
    record Hit(Kind kind,String value,URI link) {
        @Override public String toString() { return "Hit("+kind+")"; }
    }
    private record Located(Hit hit,int from,int to) {}
    record Action(Hit hit,int number) {}
    record Badge(int line,int start,int end,int number,Kind kind) {}
    record Page(List<Action> actions,List<Badge> badges) {}

    private static final int FLAGS=Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
    private static final Pattern URL=Pattern.compile(
        "(?<![\\p{L}\\p{N}_@:/])(?:https?://|www\\.)[^\\s<>“”\\\"]{1,4096}",FLAGS);
    private static final Pattern BARE_URL=Pattern.compile(
        "(?<![\\p{L}\\p{N}_@:/.-])(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.){1,5}"
        +"(?:com|org|net|it|eu|edu|gov|io|dev|app|info|co|uk|de|fr|es|nl|ch)"
        +"(?:(?:/|[?#])[^\\s<>“”\"]{0,2048})?(?![\\p{L}\\p{N}_@-]|\\.[a-z0-9])",FLAGS);
    private static final Pattern EMAIL=Pattern.compile(
        "(?<![\\w.+%@-])[a-z0-9.!#$%&'*+/=?^_{|}~-]{1,64}@[a-z0-9](?:[a-z0-9-]{0,62}\\.)+[a-z]{2,24}(?![a-z0-9@_-])",FLAGS);
    private static final String OTP_LABEL="(?:otp(?:[ \\t]+(?:code|codice))?|one[- \\t]time(?:[ \\t]+(?:password|passcode|code))?|"
        +"(?:verification|security|authentication|2fa|login)[ \\t]+code|"
        +"passcode|codice[ \\t]+(?:monouso|otp|(?:di[ \\t]+)?(?:verifica|sicurezza|conferma|accesso|autenticazione)))";
    private static final String TOKEN="([0-9](?:[ \\u00a0-]?[0-9]){3,7}|[a-z0-9]{4,8})";
    private static final Pattern OTP_BEFORE=Pattern.compile("\\b"+OTP_LABEL+
        "\\b[ \\t\\n:;=–—-]{0,18}(?:(?:is|è)[ \\t:]{1,5})?"+TOKEN+
        "(?![a-z0-9]|[ \\t-][0-9])",FLAGS);
    private static final Pattern OTP_AFTER=Pattern.compile("(?<![a-z0-9])"+TOKEN+
        "(?![a-z0-9])[ \\t:–—-]{1,7}(?:is[ \\t]+(?:your[ \\t]+)?|è[ \\t]+(?:il[ \\t]+)?(?:tuo[ \\t]+)?)?\\b"+OTP_LABEL+"\\b",FLAGS);
    // OCR can drop the narrow gap between the bold digits and the Italian verb.
    // Recover only numeric codes followed by explicit verification wording.
    private static final Pattern OTP_JOINED_IT=Pattern.compile(
        "(?<![\\p{L}\\p{N}_])(?<![0-9][ \\t\\u00a0-])([0-9](?:[ \\t\\u00a0-]?[0-9]){3,7})"
        +"(?:è|e\\u0300)[ \\t\\u00a0]*(?:(?:il|un)[ \\t\\u00a0]+)?(?:tuo[ \\t\\u00a0]+)?"
        +"codice[ \\t\\u00a0]+(?:monouso|otp|(?:di[ \\t\\u00a0]+)?"
        +"(?:verifica|sicurezza|conferma|accesso|autenticazione))(?![\\p{L}\\p{N}_])",FLAGS);
    private static final Pattern PHONE=Pattern.compile(
        "(?<![\\p{L}\\p{N}@./:\\-])(?:(?:\\+|00)[ ]?)?(?:\\([0-9]{2,5}\\)|[0-9])[0-9() .\\u00a0-]{5,23}[0-9](?![\\p{L}\\p{N}@./:\\-])");
    private static final Pattern PHONE_LABEL=Pattern.compile(
        "(?:\\b(?:tel(?:efono|ephone)?\\.?|phone|mobile|cell(?:ulare)?\\.?|call|whatsapp|telefono))[ \\t:.-]*$",FLAGS);
    private static final Pattern NOT_PHONE_LABEL=Pattern.compile(
        "(?:\\b(?:order|ordine|invoice|fattura|account|iban|date|data|serial|tracking|card|carta|codice|number|id))[ \\t#:.=-]*$",FLAGS);
    private static final Pattern DATE=Pattern.compile("(?:[0-9]{4}[-.][0-9]{1,2}[-.][0-9]{1,2}|[0-9]{1,2}[-.][0-9]{1,2}[-.][0-9]{2,4})");
    private TextIntel() {}

    static List<Hit> scan(String input) { return unique(locate(input)).values().stream().toList(); }

    static Page indexPage(List<String> renderedLines) {
        List<Located> located=locate(String.join("\n",renderedLines));
        var distinct=unique(located);
        var counts=new EnumMap<Kind,Integer>(Kind.class);
        var next=new EnumMap<Kind,Integer>(Kind.class);
        for(Hit hit:distinct.values()) counts.merge(hit.kind(),1,Integer::sum);
        var actions=new LinkedHashMap<String,Action>();
        for(var item:distinct.entrySet()) {
            Hit hit=item.getValue();
            int number=counts.get(hit.kind())>1?next.merge(hit.kind(),1,Integer::sum):0;
            actions.put(item.getKey(),new Action(hit,number));
        }
        var badges=new ArrayList<Badge>();
        int line=0,offset=0;
        for(Located occurrence:located) {
            Action action=actions.get(key(occurrence.hit()));
            while(line<renderedLines.size() && occurrence.from()>=offset+renderedLines.get(line).length()) {
                offset+=renderedLines.get(line++).length()+1;
            }
            if(line<renderedLines.size()) {
                int start=occurrence.from()-offset;
                int end=Math.min(renderedLines.get(line).length(),occurrence.to()-offset);
                if(start>=0 && end>start) badges.add(new Badge(line,start,end,action.number(),action.hit().kind()));
            }
        }
        return new Page(List.copyOf(actions.values()),List.copyOf(badges));
    }

    private static List<Located> locate(String input) {
        if(input==null || input.isBlank()) return List.of();
        String text=input.length()>60_000?input.substring(0,60_000):input;
        List<Located> hits=new ArrayList<>();
        List<Located> claimedUrls=new ArrayList<>();
        Matcher urls=URL.matcher(text);
        while(urls.find()) {
            String raw=trimUrlEnd(urls.group());
            if(raw.isEmpty()) continue;
            URI link=QrPayload.safeWeb(raw.regionMatches(true,0,"www.",0,4)?"https://"+raw:raw);
            if(link!=null) hits.add(new Located(new Hit(Kind.LINK,raw,link),urls.start(),urls.start()+raw.length()));
            claimedUrls.add(new Located(null,urls.start(),urls.end()));
        }
        Matcher emails=EMAIL.matcher(text);
        while(emails.find()) {
            String email=emails.group();
            if(!email.startsWith(".") && !email.contains("..") && !email.contains(".@")
                && !overlaps(claimedUrls,emails.start(),emails.end()))
                hits.add(new Located(new Hit(Kind.EMAIL,email,null),emails.start(),emails.end()));
        }
        Matcher bare=BARE_URL.matcher(text);
        while(bare.find()) {
            if(overlaps(hits,bare.start(),bare.end()) || overlaps(claimedUrls,bare.start(),bare.end())) continue;
            String value=trimUrlEnd(bare.group());
            URI link=QrPayload.safeWeb("https://"+value);
            if(link!=null) hits.add(new Located(new Hit(Kind.LINK,value,link),bare.start(),bare.start()+value.length()));
        }
        addOtp(text,OTP_BEFORE,hits,claimedUrls);
        addOtp(text,OTP_AFTER,hits,claimedUrls);
        addOtp(text,OTP_JOINED_IT,hits,claimedUrls);
        Matcher phones=PHONE.matcher(text);
        while(phones.find()) {
            if(overlaps(hits,phones.start(),phones.end()) || overlaps(claimedUrls,phones.start(),phones.end())) continue;
            String value=phones.group();
            String digits=value.replaceAll("[^0-9]","");
            String lead=text.substring(Math.max(0,phones.start()-28),phones.start());
            boolean international=value.startsWith("+") || value.startsWith("00");
            boolean labeled=PHONE_LABEL.matcher(lead).find();
            boolean national=digits.length()>=9 && digits.length()<=11
                && (digits.startsWith("0") || digits.startsWith("3") || digits.startsWith("800") || value.indexOf('(')>=0);
            int length=digits.length()-(value.startsWith("00")?2:0);
            if(length<8 || length>15 || DATE.matcher(value).matches()
                || (!international && (NOT_PHONE_LABEL.matcher(lead).find() || (!labeled && !national) || length>11))) continue;
            hits.add(new Located(new Hit(Kind.PHONE,value,null),phones.start(),phones.end()));
        }
        hits.sort(Comparator.comparingInt(Located::from));
        return hits;
    }

    private static LinkedHashMap<String,Hit> unique(List<Located> hits) {
        var distinct=new LinkedHashMap<String,Hit>();
        for(Located located:hits) distinct.putIfAbsent(key(located.hit()),located.hit());
        return distinct;
    }

    private static String key(Hit hit) {
        String value=switch(hit.kind()) {
            case LINK -> hit.link().toString();
            case EMAIL -> hit.value().toLowerCase(Locale.ROOT);
            case PHONE -> hit.value().replaceAll("[^+0-9]","");
            case OTP -> hit.value();
        };
        return hit.kind()+":"+value;
    }

    private static void addOtp(String text,Pattern pattern,List<Located> hits,List<Located> urls) {
        Matcher codes=pattern.matcher(text);
        while(codes.find()) {
            int from=codes.start(1),to=codes.end(1);
            if(overlaps(hits,from,to) || overlaps(urls,from,to)) continue;
            String value=codes.group(1).replaceAll("[ \\t\\u00a0-]","");
            if(value.codePoints().noneMatch(Character::isDigit)) continue;
            hits.add(new Located(new Hit(Kind.OTP,value,null),from,to));
        }
    }

    private static boolean overlaps(List<Located> list,int from,int to) {
        for(var x:list) if(from<x.to() && to>x.from()) return true;
        return false;
    }

    private static String trimUrlEnd(String original) {
        int end=original.length();
        while(end>0) {
            char c=original.charAt(end-1);
            if(".,;:!?»’'".indexOf(c)>=0) { end--; continue; }
            char opener=c==')'?'(':c==']'?'[':c=='}'?'{':0;
            if(opener!=0) {
                int balance=0;
                for(int i=0;i<end;i++) if(original.charAt(i)==opener) balance++; else if(original.charAt(i)==c) balance--;
                if(balance<0) { end--; continue; }
            }
            break;
        }
        return original.substring(0,end);
    }
}
