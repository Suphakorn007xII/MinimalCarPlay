package th.tq.car;

import java.time.Instant;
import static th.tq.car.NavigationQuota.Result.*;

public final class QuotaCheck {
    public static void main(String[] args) {
        Instant now=Instant.parse("2027-01-01T07:59:59Z");
        NavigationQuota q=new NavigationQuota();
        for(int i=0;i<799;i++) assert q.reserve(1,now)==OK;
        assert q.reserve(1,now)==WARN;
        for(int i=0;i<99;i++) assert q.reserve(1,now)==OK;
        assert q.reserve(6,now)==FINAL_WARN;
        assert q.reserve(25,now)==OK;
        assert q.reserve(19,now)==OK;
        assert q.reserve(2,now)==BLOCKED && q.usedAt(now)==949;
        assert q.reserve(1,now)==LIMIT;
        assert q.reserve(1,now)==BLOCKED && q.usedAt(now)==950;
        assert q.reserve(1,now.plusSeconds(1))==OK;
        assert q.usedAt(now)==1;
        Instant summer=Instant.parse("2027-07-01T06:59:59Z");
        assert q.reserve(10,summer)==OK && q.usedAt(summer.plusSeconds(1))==0;
        System.out.println("Quota warnings, batch limit, rollback and Pacific month boundaries passed");
    }
}
