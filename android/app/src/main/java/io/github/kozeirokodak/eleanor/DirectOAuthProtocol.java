package io.github.kozeirokodak.eleanor;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

/** Strict provider OAuth redirect validation, independent of Auth0. */
final class DirectOAuthProtocol {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String REDIRECT = "eleanor://connectors/oauth/";
    private static final String RELAY = "https://ilbhnyrcgjcljxzaxuvd.supabase.co/functions/v1/direct-oauth/";
    static String random() { byte[] b=new byte[32];RANDOM.nextBytes(b);return Base64.getUrlEncoder().withoutPadding().encodeToString(b); }
    static String challenge(String verifier) {
        try {return Base64.getUrlEncoder().withoutPadding().encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)));}
        catch(Exception e){throw new IllegalStateException("PKCE unavailable",e);}
    }
    private static boolean provider(String p) {return "github".equals(p)||"supabase".equals(p);}
    private static Map<String,String> query(URI uri) {
        if(uri.getRawFragment()!=null||uri.getRawQuery()==null||uri.getRawQuery().length()>8192)throw new IllegalArgumentException("Invalid query");
        Map<String,String> values=new HashMap<>();
        for(String part:uri.getRawQuery().split("&")){
            int at=part.indexOf('=');if(at<=0)throw new IllegalArgumentException("Bad query");
            try {
                String k=URLDecoder.decode(part.substring(0,at),"UTF-8"),v=URLDecoder.decode(part.substring(at+1),"UTF-8");
                if(values.putIfAbsent(k,v)!=null)throw new IllegalArgumentException("Duplicate query");
            }catch(java.io.UnsupportedEncodingException e){throw new IllegalStateException(e);}
        }
        return values;
    }
    static URI authorization(String provider,String value,String state,String challenge) {
        if(!provider(provider))throw new IllegalArgumentException("Unknown provider");
        URI uri=URI.create(value);
        String origin="github".equals(provider)?"https://github.com/login/oauth/authorize":"https://api.supabase.com/v1/oauth/authorize";
        URI expected=URI.create(origin);
        if(!expected.getScheme().equals(uri.getScheme())||!expected.getRawAuthority().equals(uri.getRawAuthority())||!expected.getRawPath().equals(uri.getRawPath()))throw new IllegalArgumentException("Unexpected authorization URL");
        Map<String,String> q=query(uri);
        if(!state.equals(q.get("state"))||!challenge.equals(q.get("code_challenge"))||!"S256".equals(q.get("code_challenge_method"))
            ||!"code".equals(q.get("response_type"))||!(RELAY+provider+"/callback").equals(q.get("redirect_uri"))
            ||q.getOrDefault("client_id","").isEmpty())throw new IllegalArgumentException("Authorization mismatch");
        return uri;
    }
    static String callback(String provider,URI uri,String state){
        if(!provider(provider))throw new IllegalArgumentException("Unknown provider");
        URI expected=URI.create(REDIRECT+provider);
        if(!expected.getScheme().equals(uri.getScheme())||!expected.getRawAuthority().equals(uri.getRawAuthority())||!expected.getRawPath().equals(uri.getRawPath()))throw new IllegalArgumentException("Unexpected callback");
        Map<String,String> q=query(uri);if(!state.equals(q.get("state")))throw new IllegalArgumentException("Invalid state");
        if(q.containsKey("error")&&!q.containsKey("code"))return null;
        String code=q.get("code");
        if(q.containsKey("error")||code==null||code.isEmpty()||code.length()>2048||code.matches(".*[\\x00-\\x20\\x7f].*"))throw new IllegalArgumentException("Invalid code");
        return code;
    }
}
