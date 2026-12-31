package th.tq.car;

import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;

// One instance models one billing account, not one route or one driver.
final class NavigationQuota {
    static final int FREE=1000, FIRST=800, SECOND=900, STOP=950;
    private static final ZoneId PACIFIC=ZoneId.of("America/Los_Angeles");
    enum Result { OK, WARN, FINAL_WARN, LIMIT, BLOCKED }
    private YearMonth month;
    private int used;

    int usedAt(Instant now) {
        YearMonth period=YearMonth.from(now.atZone(PACIFIC));
        if(month==null || period.isAfter(month)) {
            month=period;
            used=0;
        }
        return used;
    }

    Result reserve(int destinations,Instant now) {
        if(destinations<1 || destinations>25) throw new IllegalArgumentException("Expected 1-25 destinations");
        int before=usedAt(now);
        if(destinations>STOP-before) return Result.BLOCKED;
        used+=destinations;
        if(used==STOP) return Result.LIMIT;
        if(before<SECOND && used>=SECOND) return Result.FINAL_WARN;
        if(before<FIRST && used>=FIRST) return Result.WARN;
        return Result.OK;
    }
}
