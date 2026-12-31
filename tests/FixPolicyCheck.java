package th.tq.car;

public final class FixPolicyCheck {
    public static void main(String[] args) {
        long now=90000;
        assert FixPolicy.accept(now,now-300,7,-1,0);
        assert !FixPolicy.accept(now,now-30000,4,-1,0);
        assert !FixPolicy.accept(now,now+2000,7,-1,0);
        assert !FixPolicy.accept(now,now,0,-1,0);
        assert !FixPolicy.accept(now,now,900,now-700,6);
        assert FixPolicy.accept(now,now,8,now-500,900);
        assert !FixPolicy.accept(now,now-2000,7,now-300,5);
        assert FixPolicy.accept(now,now,400,now-16000,7);
        assert FixPolicy.initialZoom(8)>FixPolicy.initialZoom(1200);
        System.out.println("GPS freshness, accuracy, provider priority and zoom passed");
    }
}
