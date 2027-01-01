package th.tq.car;

import java.time.LocalTime;

public final class LakeTimeCheck {
    public static void main(String[] args) {
        int[] seconds=new int[4];
        int previous=0;
        for(int s=0;s<86400;s++) {
            LocalTime time=LocalTime.ofSecondOfDay(s);
            seconds[LakeTime.at(time).ordinal()]++;
            int alpha=LakeTime.duskAlpha(time);
            if(s>=66600 && s<68400) {
                assert alpha>=previous && alpha<=previous+1;
                previous=alpha;
            } else assert alpha==0;
        }
        assert previous==254;
        assert seconds[LakeTime.MORNING.ordinal()]==7200;
        assert seconds[LakeTime.DAY.ordinal()]==32400;
        assert seconds[LakeTime.EVENING.ordinal()]==7200;
        assert seconds[LakeTime.NIGHT.ordinal()]==39600;
        assert LakeTime.at(LocalTime.MIDNIGHT)==LakeTime.NIGHT;
        assert LakeTime.at(LocalTime.of(6,0))==LakeTime.MORNING;
        assert LakeTime.at(LocalTime.of(8,0))==LakeTime.DAY;
        assert LakeTime.at(LocalTime.of(17,0))==LakeTime.EVENING;
        assert LakeTime.at(LocalTime.of(19,0))==LakeTime.NIGHT;
        System.out.println("24h schedule and dusk transition passed");
    }
}
