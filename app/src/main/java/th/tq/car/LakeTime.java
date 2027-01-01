package th.tq.car;

import java.time.LocalTime;

enum LakeTime {
    MORNING, DAY, EVENING, NIGHT;

    static LakeTime at(LocalTime time) {
        int hour=time.getHour();
        if(hour<6 || hour>=19) return NIGHT;
        if(hour<8) return MORNING;
        if(hour<17) return DAY;
        return EVENING;
    }

    static int duskAlpha(LocalTime time) {
        if(time.getHour()!=18 || time.getMinute()<30) return 0;
        return ((time.getMinute()-30)*60+time.getSecond())*255/1800;
    }
}
