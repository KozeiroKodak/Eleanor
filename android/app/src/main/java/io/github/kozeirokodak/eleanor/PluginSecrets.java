package io.github.kozeirokodak.eleanor;
import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.security.KeyStore;
import java.nio.charset.StandardCharsets;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
final class PluginSecrets {
    private static final String ALIAS="eleanor.plugins.gemini.v1";
    private static SecretKey key(boolean create)throws Exception{
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        if(ks.containsAlias(ALIAS))return (SecretKey)ks.getKey(ALIAS,null);
        if(!create)throw new IllegalStateException("Chave local ausente");
        KeyGenerator g=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        g.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build());return g.generateKey();
    }
    static synchronized void save(SharedPreferences p,String value)throws Exception{
        if(!value.matches("[A-Za-z0-9_-]{20,200}"))throw new IllegalArgumentException("Formato de chave inválido");
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key(true));
        if(!p.edit().putString("gemini.cipher",Base64.encodeToString(c.doFinal(value.getBytes(StandardCharsets.UTF_8)),Base64.NO_WRAP)).putString("gemini.iv",Base64.encodeToString(c.getIV(),Base64.NO_WRAP)).commit())throw new IllegalStateException("Falha ao salvar");
    }
    static synchronized String load(SharedPreferences p)throws Exception{
        String v=p.getString("gemini.cipher","");if(v.isEmpty())return "";
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,key(false),new GCMParameterSpec(128,Base64.decode(p.getString("gemini.iv",""),Base64.NO_WRAP)));
        return new String(c.doFinal(Base64.decode(v,Base64.NO_WRAP)),StandardCharsets.UTF_8);
    }
    static synchronized boolean clear(SharedPreferences p){return p.edit().remove("gemini.cipher").remove("gemini.iv").putBoolean("enabled.gemini",false).commit();}
}
