package th.tq.car;

import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import org.json.JSONObject;

// Run with -ea and org.json on the classpath; an optional argument is an OSRM response.
public final class NavigationCheck {
    public static void main(String[] args) throws Exception {
        assert "นำทางไปสยาม".equals(WakePhrase.command("เฮ้ ปาเจโร่ นำทางไปสยาม"));
        assert "เพิ่มเสียง".equals(WakePhrase.command("เฮ้ปาเจโร่เพิ่มเสียง"));
        assert "".equals(WakePhrase.command("Hey Pajero!"));
        assert WakePhrase.command("อย่าเพิ่งเรียก เฮ้ ปาเจโร่") == null;
        assert WakePhrase.command("เปิดเพลง") == null;
        assert "เปิดคู่จอ".equals(WakePhrase.command("เฮ้, ปา เจ โร่ เปิดคู่จอ"));
        assert "เพลงถัดไป".equals(WakePhrase.command("โอเค ปาเจโร เพลงถัดไป"));
        assert "".equals(WakePhrase.command("ปาเจโร่"));
        assert "".equals(WakePhrase.command("ปาเจโร"));
        assert "พักเพลง".equals(WakePhrase.command("เฮ้ PAJERO พักเพลง"));
        assert WakePhrase.command("เฮ้ เจมินี เปิดเพลง")==null;
        assert WakePhrase.command("ปาเจโร่ สปอร์ต")==null;
        assert WakePhrase.command("Hey PajeroDev")==null;
        assert "".equals(WakePhrase.result(Arrays.asList("เฮ้ปา","Hey Pajero ปิดเสียง"),false));
        assert WakePhrase.result(Arrays.asList("เปิดเพลง","เพลงต่อไป"),false)==null;
        assert "เปิดเพลง".equals(WakePhrase.result(Arrays.asList("เปิดเพลง","เพลงต่อไป"),true));

        DrivingRoute r=new DrivingRoute(new JSONObject("{routes:[{duration:180,legs:[{steps:["+
            "{maneuver:{type:'depart'},geometry:{coordinates:[[100,13],[100.001,13]]}},"+
            "{name:'A',maneuver:{type:'turn',modifier:'left'},geometry:{coordinates:[[100.001,13],[100.001,13.001]]}},"+
            "{maneuver:{type:'arrive'},geometry:{coordinates:[[100.001,13.001],[100.001,13.001]]}}"+
            "]}]}]}"));
        assert r.match(13,100.0005);
        assert r.untilTurn()>50 && r.untilTurn()<56;
        assert r.turns.get(r.next).action.equals("เลี้ยวซ้าย");
        double before=r.progress;
        assert !r.match(13.01,100.01) && r.progress==before;
        assert r.match(13.0002,100.001) && r.next==1;
        assert r.match(13.001,100.001) && r.remaining()<1;
        if(args.length>0) {
            DrivingRoute route=new DrivingRoute(new JSONObject(Files.readString(Paths.get(args[0]))));
            for(DrivingRoute.Point p:route.line) {
                double last=route.progress;
                assert route.match(p.lat,p.lon) && route.progress>=last;
            }
            assert route.remaining()<1 && route.next==route.turns.size()-1;
            System.out.println("Route sample: "+route.line.size()+" points, "+route.turns.size()+" cues, "+route.length+" m");
        }
        System.out.println("Wake phrase and route checks passed");
    }
}
