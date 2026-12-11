package io.github.l0stbyte001.screenscope;

import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executors;
import javax.net.ssl.HttpsURLConnection;

final class LibreTranslate {
    private LibreTranslate() {}
    static final java.util.concurrent.ExecutorService WORKER=Executors.newFixedThreadPool(2,r -> {
        Thread t=new Thread(r,"libretranslate"); t.setDaemon(true); return t;
    });
    private static final int MAX_BYTES=1_048_576;
    record Catalog(Map<String,String> names,Map<String,Set<String>> targets) {
        boolean supports(String from,String to) {
            if(from.isEmpty() || from.equals(to)) return names.containsKey(to);
            Set<String> choices=targets.get(from);
            return choices==null?names.containsKey(to):choices.contains(to);
        }
    }
    record Result(List<String> texts,String source) {}
    static class Failure extends IOException {
        final int status;
        Failure(int status) { this.status=status; }
        String userMessage() {
            return switch(status) {
                case 400 -> "LibreTranslate rejected the language pair or text. Check the server’s limits.";
                case 401,403 -> "LibreTranslate refused access. Check the API key in Settings.";
                case 404 -> "LibreTranslate API was not found. Check the server URL in Settings.";
                case 413 -> "Too much text for this LibreTranslate server. Circle a smaller area.";
                case 429 -> "LibreTranslate is rate limited. Try again later.";
                default -> "LibreTranslate returned an error ("+status+").";
            };
        }
    }

    static Catalog catalog(TranslationPreferences.Config config) throws Exception {
        JSONArray response=new JSONArray(request(config.server(),"/languages",null));
        var names=new LinkedHashMap<String,String>();
        var graph=new LinkedHashMap<String,Set<String>>();
        for(int i=0;i<response.length() && i<300;i++) {
            JSONObject item=response.optJSONObject(i);
            if(item==null) continue;
            String code=item.optString("code",""), name=item.optString("name","");
            if(!code.matches("[A-Za-z0-9-]{1,24}") || name.isBlank() || name.length()>100) continue;
            if(code.equalsIgnoreCase("auto")) continue;
            names.put(code,name);
            JSONArray targets=item.optJSONArray("targets");
            if(targets!=null) {
                var set=new java.util.HashSet<String>();
                for(int j=0;j<targets.length() && j<300;j++) set.add(targets.optString(j,""));
                graph.put(code,Set.copyOf(set));
            }
        }
        if(names.isEmpty()) throw new IOException("Empty language catalog");
        return new Catalog(Map.copyOf(names),Map.copyOf(graph));
    }

    static Result translate(TranslationPreferences.Config config,String source,String target,List<String> texts) throws Exception {
        var output=new ArrayList<String>(texts.size());
        String detected="";
        for(int first=0;first<texts.size();first+=24) {
            List<String> group=texts.subList(first,Math.min(texts.size(),first+24));
            JSONObject payload=new JSONObject().put("q",group.size()==1?group.get(0):new JSONArray(group))
                .put("source",source.isEmpty() && detected.isEmpty()?"auto":source.isEmpty()?detected:source)
                .put("target",target).put("format","text");
            if(!config.apiKey().isBlank()) payload.put("api_key",config.apiKey());
            JSONObject response=new JSONObject(request(config.server(),"/translate",payload.toString()));
            Object translated=response.opt("translatedText");
            if(translated instanceof String one && group.size()==1) output.add(one);
            else if(translated instanceof JSONArray list && list.length()==group.size()) {
                for(int i=0;i<list.length();i++) {
                    if(!(list.opt(i) instanceof String)) throw new IOException("Invalid translated text");
                    output.add(list.getString(i));
                }
            } else throw new IOException("Incomplete translation");
            Object detectedResponse=response.opt("detectedLanguage");
            JSONObject firstLanguage=detectedResponse instanceof JSONObject entry?entry
                :detectedResponse instanceof JSONArray list?list.optJSONObject(0):null;
            if(detected.isEmpty() && firstLanguage!=null) {
                String candidate=firstLanguage.optString("language","");
                if(candidate.matches("[A-Za-z0-9-]{1,24}") && !candidate.equals("auto")) detected=candidate;
            }
        }
        return new Result(List.copyOf(output),detected);
    }

    private static String request(String server,String path,String body) throws Exception {
        if(Thread.currentThread().isInterrupted()) throw new InterruptedException();
        var connection=(HttpsURLConnection)URI.create(LibreEndpoint.server(server)+path).toURL().openConnection();
        try {
            connection.setInstanceFollowRedirects(false);
            connection.setUseCaches(false);
            connection.setConnectTimeout(7000);
            connection.setReadTimeout(18000);
            connection.setRequestProperty("Accept","application/json");
            if(body!=null) {
                byte[] bytes=body.getBytes(StandardCharsets.UTF_8);
                if(bytes.length>MAX_BYTES) throw new Failure(413);
                connection.setRequestMethod("POST");
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type","application/json; charset=utf-8");
                connection.setFixedLengthStreamingMode(bytes.length);
                try(var output=connection.getOutputStream()) { output.write(bytes); }
            }
            int status=connection.getResponseCode();
            if(status<200 || status>=300) throw new Failure(status);
            try(var in=connection.getInputStream(); var out=new ByteArrayOutputStream()) {
                byte[] buffer=new byte[4096];
                for(int n;(n=in.read(buffer))!=-1;) {
                    if(Thread.currentThread().isInterrupted()) throw new InterruptedException();
                    if(out.size()+n>MAX_BYTES) throw new IOException("Reply too large");
                    out.write(buffer,0,n);
                }
                return out.toString(StandardCharsets.UTF_8.name());
            }
        } finally { connection.disconnect(); }
    }
}
