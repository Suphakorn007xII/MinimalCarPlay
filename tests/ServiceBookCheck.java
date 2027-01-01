package th.tq.car;

import java.time.LocalDate;
import static th.tq.car.ServiceBook.*;

public class ServiceBookCheck {
    public static void main(String[] args) throws Exception {
        LocalDate start=LocalDate.of(2024,4,1);
        ServiceBook book=new ServiceBook(null);
        Item oil=book.items.get(7);
        assert book.count(UNSET,start)==book.items.size();
        assert book.count(DUE,start)==0 && book.count(SOON,start)==0 && !book.needsReading(start);
        oil.record(100000,start,10000,1,"service");
        assert oil.state(-1,start)==UNKNOWN;
        assert oil.state(107999,start.plusDays(23))==PLANNED;
        assert oil.state(108000,start)==SOON;
        assert oil.state(100000,start.plusDays(24))==SOON;
        assert oil.state(-1,start.plusDays(30))==DUE;
        assert oil.state(110000,start)==DUE;
        assert oil.state(115000,start.plusDays(25))==DUE;
        book.odometer=109000;
        book.reading=start;
        assert !book.needsReading(start.plusDays(6));
        assert book.needsReading(start.plusDays(7));
        assert book.list(false,start).get(0)==oil;
        oil.archived=true;
        assert book.count(SOON,start)==0 && !book.needsReading(start.plusDays(7));
        ServiceBook copy=new ServiceBook(book.encode());
        Item restored=copy.list(true,start).get(0);
        restored.archived=false;
        assert copy.count(SOON,start)==1 && restored.history.length()==1;
        restored.record(110000,start.plusMonths(1),10000,0,"again");
        assert restored.state(110000,start.plusYears(1))==PLANNED;
        assert restored.history.length()==2 && restored.dueKm==120000;
        restored.plan(-1,LocalDate.of(2024,1,31),0,1);
        assert restored.dueDay.equals(LocalDate.of(2024,2,29));
        assert restored.state(-1,LocalDate.of(2024,2,23))==PLANNED;
        assert restored.state(-1,LocalDate.of(2024,2,24))==SOON;
        System.out.println("20% distance/date, overdue precedence, stale reading, archive, round-trip and leap day passed");
    }
}
