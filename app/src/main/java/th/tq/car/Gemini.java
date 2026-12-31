package th.tq.car;

import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONArray;
import org.json.JSONObject;

final class Gemini {
    private static final String ALIAS="launcher.gemini";
    private final SharedPreferences prefs;
    Gemini(SharedPreferences prefs) { this.prefs=prefs; }

    private SecretKey key() throws Exception {
        KeyStore store=KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        if(store.containsAlias(ALIAS)) return (SecretKey)store.getKey(ALIAS,null);
        KeyGenerator generator=KeyGenerator.getInstance("AES","AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return generator.generateKey();
    }

    void store(String value) throws Exception {
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE,key());
        String encoded=Base64.encodeToString(cipher.getIV(),Base64.NO_WRAP)+":"+
            Base64.encodeToString(cipher.doFinal(value.getBytes(StandardCharsets.UTF_8)),Base64.NO_WRAP);
        prefs.edit().putString("gemini.encrypted",encoded).apply();
    }

    private String read() throws Exception {
        String[] parts=prefs.getString("gemini.encrypted","").split(":");
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,Base64.decode(parts[0],Base64.NO_WRAP)));
        return new String(cipher.doFinal(Base64.decode(parts[1],Base64.NO_WRAP)),StandardCharsets.UTF_8);
    }

    private JSONObject content(String text) throws Exception {
        return new JSONObject().put("parts",new JSONArray().put(new JSONObject().put("text",text)));
    }

    JSONObject request(String text) throws Exception {
        JSONObject body=new JSONObject()
            .put("systemInstruction",content("Classify one Thai car launcher command. Reply only JSON with action (music, map, pause, next, previous, home, apps or unknown) and query (only the destination or song/artist as spoken, otherwise empty string). No URLs. Negated or ambiguous means unknown."))
            .put("contents",new JSONArray().put(content(text)))
            .put("generationConfig",new JSONObject().put("responseMimeType","application/json"));
        URL url=new URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.1-flash-lite:generateContent");
        HttpsURLConnection connection=(HttpsURLConnection)url.openConnection();
        try {
            connection.setConnectTimeout(7000);connection.setReadTimeout(10000);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestMethod("POST");connection.setDoOutput(true);
            connection.setRequestProperty("x-goog-api-key",read());
            connection.setRequestProperty("Content-Type","application/json");
            try(OutputStream out=connection.getOutputStream()) {
                out.write(body.toString().getBytes(StandardCharsets.UTF_8));
            }
            try(InputStream in=connection.getInputStream()) {
                ByteArrayOutputStream bytes=new ByteArrayOutputStream();
                byte[] buffer=new byte[4096];
                int count;
                while((count=in.read(buffer))!=-1) bytes.write(buffer,0,count);
                JSONObject response=new JSONObject(bytes.toString("UTF-8"));
                return new JSONObject(response.getJSONArray("candidates").getJSONObject(0)
                    .getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text"));
            }
        } finally { connection.disconnect(); }
    }
}
