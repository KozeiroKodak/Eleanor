package io.github.kozeirokodak.eleanor;

final class AuthSessionPolicy {
    static boolean refreshDue(long expiry,long now){return expiry<=now+60;}
    static boolean retry(int status,boolean refreshed){return status==401&&!refreshed;}
    static boolean revoked(int status,String reason){
        return (status==400||status==401||status==403)&&
            ("refresh_token_not_found".equals(reason)||"refresh_token_already_used".equals(reason)
             ||"session_not_found".equals(reason)||"session_expired".equals(reason));
    }
}
