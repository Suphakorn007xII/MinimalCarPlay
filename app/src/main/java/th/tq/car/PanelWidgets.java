package th.tq.car;

import android.app.Activity;
import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import java.util.ArrayList;

/** Each provider has its own widget so switching music providers preserves its configuration. */
final class PanelWidgets extends AppWidgetHost {
    private static final int BIND=51, CONFIGURE=52;
    private final HomeActivity a;
    private final AppWidgetManager manager;
    private boolean listening;
    private int pending;
    private String target;

    PanelWidgets(HomeActivity owner,Bundle state) {
        super(owner,400);
        a=owner;
        manager=AppWidgetManager.getInstance(a);
        if(state!=null) {
            pending=state.getInt("pendingWidget");
            target=state.getString("pendingPackage");
        }
    }

    void save(Bundle state) {
        state.putInt("pendingWidget",pending);
        state.putString("pendingPackage",target);
    }

    void start() {
        if(manager==null || listening) return;
        try { startListening();listening=true; }
        catch(RuntimeException unsupported) { listening=false; }
    }

    void stop() {
        if(!listening) return;
        listening=false;
        try { stopListening(); } catch(RuntimeException ignored) {}
    }

    void clear() { clearViews(); }

    private String app(String panel) { return panel.equals("Maps")?"Google Maps":a.musicName(); }
    private String pref(String pkg) { return "widget."+pkg; }
    void builtIn(String panel) {
        a.prefs.edit().putBoolean("native."+a.packageFor(app(panel)),true).apply();
    }

    void choose(String panel) {
        String name=app(panel),pkg=a.packageFor(name);
        ArrayList<AppWidgetProviderInfo> options=new ArrayList<>();
        ArrayList<String> labels=new ArrayList<>();
        labels.add(panel.equals("Maps")?"นำทางใน Launcher • OSRM":"ปกเพลงเต็มแผง • Launcher");
        if(manager!=null) {
            try {
                for(AppWidgetProviderInfo info:manager.getInstalledProviders()) {
                    if(!pkg.equals(info.provider.getPackageName())) continue;
                    labels.add("วิดเจ็ต • "+info.loadLabel(a.getPackageManager()));
                    options.add(info);
                }
            } catch(RuntimeException unavailable) { a.message("ระบบไม่อนุญาตให้อ่านวิดเจ็ต"); }
        }
        labels.add("เปิด "+name+" ภายนอก ↗");
        String title=options.isEmpty()?name+" • ไม่พบวิดเจ็ตในเครื่อง":name+" • เลือกการแสดงผล";
        a.choose(title,labels.toArray(new String[0]),index->{
            if(index==0) {
                int old=a.prefs.getInt(pref(pkg),0);
                a.prefs.edit().remove(pref(pkg)).apply();
                release(old);
                a.home();
            } else if(index==labels.size()-1) a.open(name);
            else bind(pkg,options.get(index-1));
        });
    }

    private void bind(String pkg,AppWidgetProviderInfo info) {
        if(pending!=0) cancel();
        try {
            pending=allocateAppWidgetId();
            if(pending<=0) { failed();return; }
            target=pkg;
            Bundle options=new Bundle();
            options.putInt(AppWidgetManager.OPTION_APPWIDGET_HOST_CATEGORY,AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN);
            if(manager.bindAppWidgetIdIfAllowed(pending,info.provider,options)) configure();
            else {
                Intent intent=new Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,pending)
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER,info.provider)
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_OPTIONS,options);
                a.startActivityForResult(intent,BIND);
            }
        } catch(RuntimeException unavailable) { failed(); }
    }

    private AppWidgetProviderInfo bound(int id,String pkg) {
        AppWidgetProviderInfo info=manager.getAppWidgetInfo(id);
        return info!=null && info.provider.getPackageName().equals(pkg)?info:null;
    }

    private void configure() {
        AppWidgetProviderInfo info=bound(pending,target);
        if(info==null) failed();
        else if(info.configure!=null) startAppWidgetConfigureActivityForResult(a,pending,0,CONFIGURE,null);
        else finishBinding();
    }

    void result(int request,int result) {
        if((request!=BIND && request!=CONFIGURE) || pending==0) return;
        if(result!=Activity.RESULT_OK) { cancel();a.message("ยกเลิกการเพิ่มวิดเจ็ต");return; }
        try {
            if(request==BIND) configure();
            else finishBinding();
        } catch(RuntimeException unavailable) { failed(); }
    }

    private void finishBinding() {
        if(bound(pending,target)==null) { failed();return; }
        // Keep the old widget until both permission and configuration have succeeded.
        int old=a.prefs.getInt(pref(target),0);
        a.prefs.edit().putInt(pref(target),pending).putBoolean("native."+target,false).apply();
        pending=0;target=null;
        release(old);
        a.home();
    }

    private void release(int id) {
        if(id>0) try { deleteAppWidgetId(id); } catch(RuntimeException ignored) {}
    }
    private void cancel() { release(pending);pending=0;target=null; }
    private void failed() { cancel();a.message("เพิ่มวิดเจ็ตไม่ได้ ตรวจสิทธิ์วิดเจ็ตของเครื่อง"); }

    View view(String panel) {
        String name=app(panel),pkg=a.packageFor(name);
        int id=a.prefs.getInt(pref(pkg),0);
        if(id==0 || manager==null || a.prefs.getBoolean("native."+pkg,true)) return null;
        try {
            AppWidgetProviderInfo info=bound(id,pkg);
            if(info==null) return null;
            AppWidgetHostView widget=createView(a,id,info);
            widget.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
                if(r<=l || b<=t || (r-l==or-ol && b-t==ob-ot)) return;
                float density=v.getResources().getDisplayMetrics().density;
                int w=Math.round((r-l)/density),h=Math.round((b-t)/density);
                try { widget.updateAppWidgetSize(new Bundle(),w,h,w,h); }
                catch(RuntimeException unavailable) { a.message("วิดเจ็ตไม่รองรับการปรับขนาด"); }
            });
            LinearLayout container=a.column(),bar=a.row();
            container.setBackground(a.bg(0xff1b2532));
            a.flex(bar,a.text(name+"  •  วิดเจ็ต ▾",19,v->choose(panel)),1);
            a.add(bar,a.image(R.drawable.expand,"สลับเต็มจอ",v->a.expand(panel)),62,58);
            a.add(container,bar,-1,60);
            a.flex(container,widget,1);
            return container;
        } catch(RuntimeException unavailable) {
            a.message("โหลดวิดเจ็ตไม่ได้ ใช้แผง Launcher แทน");return null;
        }
    }
}
