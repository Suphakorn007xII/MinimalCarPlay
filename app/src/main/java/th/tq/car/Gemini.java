package th.tq.car;

import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLException;
import org.json.JSONArray;
import org.json.JSONObject;

final class Gemini {
    static final String MODEL="gemini-3.1-flash-lite";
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
        prefs.edit().putString("gemini.encrypted",encoded).remove("gemini.disabled").apply();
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

    private static final class HttpFailure extends IOException {
        final int status;
        HttpFailure(int status) { this.status=status; }
    }

    static String describe(Exception error) {
        if(error instanceof HttpFailure) {
            int status=((HttpFailure)error).status;
            String code="HTTP "+status+" • ";
            switch(status) {
                case 400:return code+"ตรวจรูปแบบคีย์และคำขอ";
                case 401:return code+"การยืนยันคีย์ไม่ผ่าน";
                case 403:return code+"ตรวจสิทธิ์คีย์และการเปิดใช้ Gemini API";
                case 404:return code+"ไม่พบโมเดล "+MODEL;
                case 429:return code+"เกินโควตาหรือเรียกถี่เกินไป";
                default:return code+(status>=500?"บริการขัดข้อง ลองใหม่ภายหลัง":"Gemini ปฏิเสธคำขอ");
            }
        }
        if(error instanceof SocketTimeoutException) return "หมดเวลารอ Gemini";
        if(error instanceof UnknownHostException) return "หาเซิร์ฟเวอร์ไม่พบ ตรวจอินเทอร์เน็ตหรือ DNS";
        if(error instanceof SSLException) return "เชื่อมต่อ HTTPS ไม่ได้ ตรวจวันเวลาเครื่อง";
        if(error instanceof IOException) return "เชื่อมต่อไม่ได้ ตรวจเครือข่าย";
        if(error instanceof org.json.JSONException) return "Gemini ตอบกลับในรูปแบบที่แอปอ่านไม่ได้";
        return "อ่านคีย์ไม่ได้ ลองตั้งค่าคีย์อีกครั้ง";
    }

    JSONObject request(String text) throws Exception {
        JSONObject body=new JSONObject()
            .put("systemInstruction",content("Classify one Thai car launcher command. Reply only JSON with action (music, map, pause, next, previous, home, apps or unknown) and query (only the destination or song/artist as spoken, otherwise empty string). No URLs. Negated or ambiguous means unknown."))
            .put("contents",new JSONArray().put(content(text)))
            .put("generationConfig",new JSONObject().put("responseMimeType","application/json"));
        URL url=new URL("https://generativelanguage.googleapis.com/v1beta/models/"+MODEL+":generateContent");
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
            int status=connection.getResponseCode();
            if(status!=200) throw new HttpFailure(status);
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
