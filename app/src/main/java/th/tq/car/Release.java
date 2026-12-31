package th.tq.car;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

final class Release {
    static final String REPO="Suphakorn007xII/MinimalCarPlay";
    static final String PAGE="https://github.com/"+REPO+"/releases";
    final String name,url,hash;
    final boolean preview;
    final long size;

    private Release(String tag,JSONObject asset,boolean preview) throws JSONException {
        this.name=tag.substring(1);
        this.preview=preview;
        this.url=PAGE+"/download/"+tag+"/"+asset.getString("name");
        this.hash=asset.optString("digest","");
        this.size=asset.getLong("size");
    }

    private static int compare(String left,String right) {
        String[] a=left.split("\\."),b=right.split("\\.");
        for(int i=0;i<3;i++) {
            int cmp=Integer.compare(Integer.parseInt(a[i]),Integer.parseInt(b[i]));
            if(cmp!=0) return cmp;
        }
        return 0;
    }

    static Release newer(String current,JSONArray releases) throws JSONException {
        Release best=null;
        for(int i=0;i<releases.length();i++) {
            JSONObject item=releases.getJSONObject(i);
            String tag=item.optString("tag_name");
            if(item.optBoolean("draft") || !tag.matches("v\\d{1,6}\\.\\d{1,6}\\.\\d{1,6}")) continue;
            if(compare(tag.substring(1),best==null?current:best.name)<=0) continue;
            JSONArray assets=item.getJSONArray("assets");
            for(int j=0;j<assets.length();j++) {
                JSONObject file=assets.getJSONObject(j);
                if(("MinimalCarPlay-"+tag+".apk").equals(file.optString("name")) &&
                        "uploaded".equals(file.optString("state"))) {
                    best=new Release(tag,file,item.optBoolean("prerelease"));
                    break;
                }
            }
        }
        return best;
    }
}
