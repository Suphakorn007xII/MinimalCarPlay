package th.tq.car;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

final class ServiceBook {
    static final int DUE=0, SOON=1, UNKNOWN=2, PLANNED=3, UNSET=4;
    static final int MAX_KM=9999999;
    private static final String[] TOPICS={
        "ตรวจระดับน้ำมันเบรกและรอยรั่ว","เปลี่ยนน้ำมันเบรก","ตรวจผ้าเบรกและจานเบรก",
        "เปลี่ยนผ้าเบรก","ตรวจลมยาง ดอกยาง และยางอะไหล่","เปลี่ยนยาง",
        "สลับยาง / ตั้งศูนย์ / ถ่วงล้อ","เปลี่ยนน้ำมันเครื่องและไส้กรอง","เปลี่ยนน้ำมันเกียร์",
        "ตรวจระดับน้ำหล่อเย็นและรอยรั่ว","เปลี่ยนน้ำหล่อเย็น","ตรวจแบตเตอรี่และระบบชาร์จ",
        "เปลี่ยนแบตเตอรี่","ตรวจพวงมาลัยและช่วงล่าง","ตรวจไฟหน้า ไฟเบรก และไฟเลี้ยว",
        "เติมน้ำฉีดกระจก / ตรวจใบปัด","เปลี่ยนกรองอากาศเครื่องยนต์","เปลี่ยนกรองแอร์",
        "เปลี่ยนกรองเชื้อเพลิง","ตรวจสายพานและท่อยาง","ตรวจระบบไทม์มิ่งตามคู่มือ",
        "เปลี่ยนน้ำมันเฟืองท้าย","ตรวจน้ำมันเกียร์โอน (4WD)","เปลี่ยนหัวเทียน (เบนซิน)",
        "ตรวจหัวเผา (ดีเซล)","ตรวจสภาพรถ / ต่อภาษี / พ.ร.บ."
    };
    int odometer=-1;
    LocalDate reading;
    final List<Item> items=new ArrayList<>();

    static LocalDate date(String value) { return value.isEmpty()?null:LocalDate.parse(value); }
    static String iso(LocalDate day) { return day==null?"":day.toString(); }

    static final class Item {
        String name;
        int dueKm=-1, everyKm, months;
        LocalDate dueDay,startDay;
        int startKm=-1;
        boolean archived;
        JSONArray history=new JSONArray();

        Item(String title) { name=title; }
        int state(int km,LocalDate today) {
            if(dueKm<0 && dueDay==null) return UNSET;
            if((dueKm>=0 && km>=dueKm) || (dueDay!=null && !today.isBefore(dueDay))) return DUE;
            if((dueKm>=0 && km>=0 && startKm>=0 && (dueKm-km)*5L<=dueKm-startKm) ||
                    (dueDay!=null && startDay!=null && ChronoUnit.DAYS.between(today,dueDay)*5
                            <=ChronoUnit.DAYS.between(startDay,dueDay))) return SOON;
            return dueKm>=0 && km<0?UNKNOWN:PLANNED;
        }
        void record(int km,LocalDate day,int interval,int period,String note) throws JSONException {
            JSONObject last=history.optJSONObject(history.length()-1);
            if(day==null || day.isAfter(LocalDate.now()) || km>MAX_KM || km<0 ||
                    interval<0 || interval>MAX_KM-km || period<0 || period>600 ||
                    (last!=null && (day.isBefore(date(last.getString("day"))) || km<last.getInt("km"))))
                throw new IllegalArgumentException();
            history.put(new JSONObject().put("km",km).put("day",iso(day)).put("note",note));
            plan(km,day,interval,period);
        }
        void plan(int km,LocalDate day,int interval,int period) {
            everyKm=interval;months=period;
            startKm=km;startDay=day;
            dueKm=interval==0?-1:km+interval;
            dueDay=period==0?null:day.plusMonths(period);
        }
    }

    ServiceBook(String stored) throws JSONException {
        if(stored==null) {
            for(String name:TOPICS) items.add(new Item(name));
            return;
        }
        JSONObject data=new JSONObject(stored);
        odometer=data.getInt("km");
        reading=date(data.getString("reading"));
        JSONArray list=data.getJSONArray("items");
        for(int i=0;i<list.length();i++) {
            JSONObject row=list.getJSONObject(i);
            Item item=new Item(row.getString("name"));
            item.dueKm=row.getInt("dueKm");
            item.startKm=row.getInt("startKm");
            item.startDay=date(row.getString("startDay"));
            item.dueDay=date(row.getString("dueDay"));
            item.months=row.getInt("months");
            item.everyKm=row.getInt("everyKm");
            item.archived=row.getBoolean("archived");
            item.history=row.getJSONArray("history");
            items.add(item);
        }
    }

    String encode() throws JSONException {
        JSONArray rows=new JSONArray();
        for(Item item:items) rows.put(new JSONObject().put("name",item.name).put("dueKm",item.dueKm)
                .put("startKm",item.startKm).put("startDay",iso(item.startDay))
                .put("dueDay",iso(item.dueDay)).put("months",item.months).put("everyKm",item.everyKm)
                .put("archived",item.archived).put("history",item.history));
        return new JSONObject().put("km",odometer).put("reading",iso(reading)).put("items",rows).toString();
    }

    List<Item> list(boolean archived,LocalDate today) {
        List<Item> rows=new ArrayList<>();
        for(Item item:items) if(item.archived==archived) rows.add(item);
        rows.sort((x,y)->Integer.compare(x.state(odometer,today),y.state(odometer,today)));
        return rows;
    }

    boolean needsReading(LocalDate today) {
        if(reading!=null && reading.plusDays(7).isAfter(today)) return false;
        for(Item item:items) if(!item.archived && item.dueKm>=0) return true;
        return false;
    }

    int count(int state,LocalDate today) {
        int n=0;
        for(Item item:items) if(!item.archived && item.state(odometer,today)==state) n++;
        return n;
    }
}
