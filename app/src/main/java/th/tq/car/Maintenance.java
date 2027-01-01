package th.tq.car;

import android.Manifest;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.Intent;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.provider.Settings;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.json.JSONObject;
import th.tq.car.ServiceBook.Item;

final class Maintenance {
    static final int PERMISSION=805;
    private static final String[] STATES={"ถึงกำหนด","ใกล้ครบ","รอเลขไมล์","ตั้งเตือนแล้ว","ยังไม่ตั้งรอบ"};
    private static final int[] COLORS={0xffff9188,0xffffcc63,0xff9dd7ff,0xff76ddc3,0xff9aaec0};
    private static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("dd/MM/uuuu",Locale.US);
    private final HomeActivity a;
    final TextView badge;
    private ServiceBook book;
    private LocalDate checked;
    private boolean history;
    private LinearLayout table;
    private TextView alerts;

    Maintenance(HomeActivity activity) {
        a=activity;
        badge=a.text("Maintenance",21,v->openList());
        badge.setVisibility(View.GONE);
        badge.setPadding(a.p(20),0,a.p(20),0);
        Drawable icon=a.getDrawable(R.drawable.service_wrench).mutate();
        icon.setBounds(0,0,a.p(34),a.p(34));
        badge.setCompoundDrawablePadding(a.p(10));
        badge.setCompoundDrawables(icon,null,null,null);
        load();
    }

    void openList() { history=false;a.openMaintenance(); }

    private void load() {
        try { book=new ServiceBook(a.prefs.getString(MaintenanceJob.BOOK,null)); }
        catch(Exception invalid) { book=null; }
    }

    void checkDay() {
        if(!LocalDate.now().equals(checked)) {
            refresh();
            if(table!=null && table.isShown()) a.openMaintenance();
        }
    }

    void refresh() {
        checked=LocalDate.now();
        if(book==null) {
            badge.setText("Maintenance • อ่านข้อมูลไม่ได้");
            badge.setBackground(a.bg(0xffa32932));
            badge.setVisibility(View.VISIBLE);
            return;
        }
        int due=book.count(ServiceBook.DUE,checked),soon=book.count(ServiceBook.SOON,checked);
        boolean stale=book.needsReading(checked);
        badge.setVisibility(due>0 || soon>0 || stale?View.VISIBLE:View.GONE);
        String label="Maintenance";
        if(due>0) label+="  •  ถึงกำหนด "+due;
        if(soon>0) label+="  •  ใกล้ครบ "+soon;
        if(stale) label+="  •  อัปเดตเลขไมล์";
        badge.setText(label);
        badge.setBackground(a.bg(due>0?0xffa32932:soon>0||stale?0xffffc657:0xe00b2539));
        int color=due==0 && (soon>0||stale)?0xff241b0a:0xfff3f7ff;
        badge.setTextColor(color);
        badge.getCompoundDrawables()[0].setTint(color);
        boolean on=a.prefs.getBoolean(MaintenanceJob.ALERTS,false);
        boolean available=on && MaintenanceJob.enabled(a);
        boolean scheduled=available && MaintenanceJob.schedule(a,true);
        if(alerts!=null) alerts.setText(!on?"แจ้งเตือนระบบ: ปิด":!available?"ตรวจสิทธิ์แจ้งเตือน":
                scheduled?"แจ้งเตือนระบบ: เปิด":"เตือนเฉพาะในแอป");
        if(available) MaintenanceJob.check(a,a.prefs,book);
    }

    private void toggle() {
        if(a.prefs.getBoolean(MaintenanceJob.ALERTS,false) && MaintenanceJob.enabled(a)) {
            a.prefs.edit().putBoolean(MaintenanceJob.ALERTS,false).remove(MaintenanceJob.LAST).apply();
            MaintenanceJob.schedule(a,false);
        } else if(Build.VERSION.SDK_INT>=33 && a.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=0) {
            a.requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},PERMISSION);
            return;
        } else { permissionResult();return; }
        refresh();
    }

    void permissionResult() {
        if(MaintenanceJob.enabled(a)) a.prefs.edit().putBoolean(MaintenanceJob.ALERTS,true).apply();
        else new AlertDialog.Builder(a).setTitle("แจ้งเตือนระบบไม่ได้")
                .setMessage("หน้าแรกยังเตือนตามปกติ เปิดสิทธิ์ใน Android แล้วกลับมาเปิดแจ้งเตือนระบบอีกครั้ง")
                .setPositiveButton("ตั้งค่า Android",(d,i)->a.launch(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE,a.getPackageName()))).setNegativeButton("ปิด",null).show();
        refresh();
    }

    private static String km(int value) { return value<0?"—":String.format(Locale.US,"%,d",value); }
    private static String date(LocalDate value) { return value==null?"—":DATE.format(value); }

    void show(LinearLayout parent) {
        if(book==null) { a.flex(parent,a.text("อ่านประวัติไม่ได้ • ไม่เขียนทับข้อมูลเดิม",24,null),1);return; }
        LinearLayout body=a.column(),bar=a.row();
        a.flex(parent,body,1);
        a.add(body,bar,-1,66);
        a.flex(bar,a.text("Maintenance",28,null),22);
        a.flex(bar,a.button("เลขไมล์  "+km(book.odometer)+" กม.",v->odometer()),25);
        a.flex(bar,a.button(history?"ดูกำหนดถัดไป":"ประวัติ",v->{history=!history;a.openMaintenance();}),15);
        alerts=a.button("",v->toggle());
        a.flex(bar,alerts,20);
        a.flex(bar,a.button("กู้คืน",v->restore()),10);
        TextView plus=a.button("+ Topic",v->create());
        plus.setBackground(a.bg(0xff00634f));
        a.flex(bar,plus,12);
        refresh();
        a.add(body,a.text("เลขไมล์กรอกเอง • อัปเดต "+date(book.reading)+"  |  "+(history?"วันที่ทำจริง":
                "กำหนดถัดไป • เตือนเมื่อเหลือ 20% ของระยะหรือเวลา")+"  |  แตะแถวเพื่อจัดการ • กดค้างเพื่อลบ",18,null),-1,46);
        a.add(body,row("Topic","KM","Date",0xff94e6ed,true),-1,48);
        ScrollView scroll=new ScrollView(a);
        table=a.column();scroll.addView(table);
        a.flex(body,scroll,1);
        if(history) {
            class Entry {
                final Item item;
                final JSONObject record;
                Entry(Item item,JSONObject record) { this.item=item;this.record=record; }
            }
            ArrayList<Entry> records=new ArrayList<>();
            for(Item item:book.items) if(!item.archived) {
                for(int n=item.history.length()-1;n>=0;n--) {
                    JSONObject record=item.history.optJSONObject(n);
                    if(record!=null) records.add(new Entry(item,record));
                }
            }
            records.sort((x,y)->y.record.optString("day").compareTo(x.record.optString("day")));
            for(Entry entry:records) {
                JSONObject record=entry.record;
                addRow(entry.item,entry.item.name,km(record.optInt("km")),date(ServiceBook.date(record.optString("day"))),0xffd2f0f6);
            }
        } else for(Item item:book.list(false,checked)) {
            int state=item.state(book.odometer,checked);
            addRow(item,item.name+"  •  "+STATES[state],km(item.dueKm),date(item.dueDay),COLORS[state]);
        }
        if(table.getChildCount()==0) a.add(table,a.text(history?"ยังไม่มีประวัติการทำจริง":"แตะ + Topic หรือ กู้คืน",22,null),-1,100);
        TextView safety=a.text("น้ำมันเบรกต่ำกว่า MIN หรือเบรกผิดปกติ: งดขับและให้ช่างตรวจ อย่าเติมอย่างเดียว • ตั้งรอบตามคู่มือรถ",18,null);
        safety.setTextColor(0xffffc68f);
        a.add(body,safety,-1,46);
    }

    private LinearLayout row(String title,String distance,String day,int color,boolean header) {
        LinearLayout line=a.row();
        line.setBackground(a.bg(header?0xff143849:table.getChildCount()%2==0?0xff12202e:0xff192a3a));
        TextView topic=a.text(title,21,null);
        topic.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        topic.setPadding(a.p(22),0,0,0);
        topic.setTextColor(color);
        a.flex(line,topic,60);
        a.flex(line,a.text(distance,22,null),18);
        a.flex(line,a.text(day,22,null),22);
        return line;
    }

    private void addRow(Item item,String label,String distance,String day,int color) {
        LinearLayout line=row(label,distance,day,color,false);
        line.setOnClickListener(v->details(item));
        line.setOnLongClickListener(v->{
            new AlertDialog.Builder(a).setTitle("ลบ "+item.name+" ?")
                .setMessage("นำออกจากตารางและหยุดเตือน ประวัติยังอยู่ในเมนูกู้คืน")
                .setPositiveButton("ลบออก",(d,i)->{item.archived=true;save();})
                .setNegativeButton("ยกเลิก",null).show();
            return true;
        });
        a.add(table,line,-1,65);
    }

    private void save() {
        try {
            a.prefs.edit().putString(MaintenanceJob.BOOK,book.encode()).apply();
            a.message("บันทึกแล้ว");
        } catch(Exception invalid) { load();a.message("บันทึกไม่ได้"); }
        a.openMaintenance();
    }

    private void restore() {
        List<Item> deleted=book.list(true,checked);
        if(deleted.isEmpty()) { a.message("ไม่มีรายการที่ลบ");return; }
        String[] labels=new String[deleted.size()];
        for(int i=0;i<labels.length;i++) labels[i]=deleted.get(i).name;
        a.choose("กู้คืนรายการและการเตือน",labels,i->{deleted.get(i).archived=false;history=false;save();});
    }

    private EditText field(LinearLayout form,String label,String value,boolean number) {
        EditText input=new EditText(a);
        input.setSingleLine();
        if(number) input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(number?8:120)});
        input.setText(value);
        input.setHint(label);
        form.addView(input,-1,-2);
        return input;
    }

    private interface Submit { void run() throws Exception; }
    private void form(String title,LinearLayout body,Submit submit) {
        ScrollView scroll=new ScrollView(a);
        scroll.setPadding(a.p(28),0,a.p(28),0);
        scroll.addView(body);
        AlertDialog dialog=new AlertDialog.Builder(a).setTitle(title).setView(scroll)
                .setPositiveButton("บันทึก",null).setNegativeButton("ยกเลิก",null).show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            try { submit.run();dialog.dismiss();save(); }
            catch(Exception invalid) { a.message(invalid.getMessage()==null?"ตรวจวันที่ เลขไมล์ และรอบอีกครั้ง":invalid.getMessage()); }
        });
    }

    private void create() {
        LinearLayout body=a.column();
        EditText name=field(body,"ชื่อรายการใหม่","",false);
        form("เพิ่ม Topic",body,()->{
            String title=name.getText().toString().trim();
            if(title.isEmpty() || title.length()>50) throw new IllegalArgumentException("ระบุชื่อ 1–50 ตัวอักษร");
            for(Item item:book.items) if(item.name.equalsIgnoreCase(title))
                throw new IllegalArgumentException(item.archived?"มีชื่อนี้ในเมนูกู้คืน":"ชื่อซ้ำ");
            book.items.add(0,new Item(title));
            history=false;
        });
    }

    private int number(EditText field,int empty) {
        String text=field.getText().toString().trim();
        if(text.isEmpty()) return empty;
        int value=Integer.parseInt(text);
        if(value<0 || value>ServiceBook.MAX_KM) throw new IllegalArgumentException("เลขเกินช่วงที่รองรับ");
        return value;
    }

    private void odometer() {
        LinearLayout body=a.column();
        EditText km=field(body,"เลขไมล์ปัจจุบัน (กม.)",book.odometer<0?"":""+book.odometer,true);
        form("เลขไมล์รถวันนี้ • ไม่อ่านจาก GPS",body,()->{
            int value=number(km,-1);
            if(value<0) throw new IllegalArgumentException("กรอกเลขไมล์ปัจจุบัน");
            for(Item item:book.items) if(!item.archived && value<item.startKm)
                throw new IllegalArgumentException("ต่ำกว่าเลขไมล์เริ่มรอบ "+item.name);
            book.odometer=value;book.reading=LocalDate.now();
        });
    }

    private void details(Item item) {
        StringBuilder text=new StringBuilder("กำหนดถัดไป: "+km(item.dueKm)+" กม.  /  "+date(item.dueDay));
        if(item.dueKm>=0 && book.odometer>=0) text.append("\nต่างจากเลขไมล์ล่าสุด: ").append(item.dueKm-book.odometer).append(" กม.");
        text.append("\n\nประวัติ • ล่าสุดก่อน");
        if(item.history.length()==0) text.append("\nยังไม่มีบันทึก");
        for(int i=item.history.length()-1;i>=0;i--) {
            JSONObject r=item.history.optJSONObject(i);
            text.append("\n").append(date(ServiceBook.date(r.optString("day")))).append("  •  ")
                    .append(km(r.optInt("km"))).append(" กม.  ").append(r.optString("note"));
        }
        new AlertDialog.Builder(a).setTitle(item.name).setMessage(text)
                .setPositiveButton("บันทึกที่ทำจริง",(d,i)->edit(item,true))
                .setNeutralButton("ตั้งรอบเตือน",(d,i)->edit(item,false))
                .setNegativeButton("ปิด",null).show();
    }

    private void edit(Item item,boolean record) {
        LinearLayout body=a.column();
        LocalDate today=LocalDate.now();
        int start=record || item.startKm<0?book.odometer:item.startKm;
        TextView day=a.button("",v->{
            LocalDate current=(LocalDate)v.getTag();
            DatePickerDialog picker=new DatePickerDialog(a,(d,y,m,n)->setDay((TextView)v,LocalDate.of(y,m+1,n)),
                    current.getYear(),current.getMonthValue()-1,current.getDayOfMonth());
            picker.getDatePicker().setMaxDate(System.currentTimeMillis());
            picker.show();
        });
        setDay(day,record || item.startDay==null?today:item.startDay);
        a.add(body,day,-1,62);
        a.add(body,a.text(record?"เลขไมล์วันที่ทำจริง":"เลขไมล์เริ่มรอบ • ไม่เพิ่มประวัติ",19,null),-1,40);
        EditText km=field(body,"กม.",start<0?"":""+start,true);
        if(!record && item.startKm<0 && item.startDay==null) {
            a.add(body,a.text("แก้เลขไมล์และวันที่ให้ตรงกับครั้งที่ทำล่าสุด",17,null),-1,38);
        }
        a.add(body,a.text("รอบตามคู่มือ • เว้นว่างถ้าไม่ใช้",19,null),-1,44);
        a.add(body,a.text("ทุกกี่กิโลเมตร (ไม่ใช่เลขไมล์ครั้งถัดไป)",18,null),-1,40);
        EditText interval=field(body,"จำนวนกม.",item.everyKm==0?"":""+item.everyKm,true);
        a.add(body,a.text("ทุกกี่เดือน",18,null),-1,40);
        EditText period=field(body,"จำนวนเดือน",item.months==0?"":""+item.months,true);
        EditText note=record?field(body,"หมายเหตุ / อู่ / ค่าใช้จ่าย","",false):null;
        form(item.name,body,()->{
            LocalDate chosen=(LocalDate)day.getTag();
            int from=number(km,-1),distance=number(interval,0),months=number(period,0);
            if(from<0 && (record || distance>0)) throw new IllegalArgumentException("ระบุเลขไมล์เริ่มรอบ");
            if(months>600 || from+distance>ServiceBook.MAX_KM) throw new IllegalArgumentException("ตรวจระยะหรือเดือน");
            if(record) item.record(from,chosen,distance,months,note.getText().toString().trim());
            else item.plan(from,chosen,distance,months);
            if(from>book.odometer || (record && from>=0 && from==book.odometer && chosen.equals(today))) {
                book.odometer=from;book.reading=chosen;
            }
            history=false;
        });
    }

    private void setDay(TextView button,LocalDate day) {
        button.setTag(day);button.setText("วันที่เริ่มรอบ  •  "+date(day)+"  ▾");
    }
}
