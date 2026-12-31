package th.tq.car;

final class TripTargetCheck {
    public static void main(String[] args) {
        TripTarget pin=new TripTarget("  13.7455, 100.534  ");
        assert pin.coordinates && pin.label.equals("13.7455,100.534");
        assert new TripTarget("-90,180").coordinates;
        assert !new TripTarget("Terminal 21, Bangkok").coordinates;
        for(String invalid:new String[]{" ", "100.534,13.7455","0,-181","-91,0"}) {
            try {
                new TripTarget(invalid);
                throw new AssertionError("Accepted invalid destination");
            } catch(IllegalArgumentException expected) { }
        }
        System.out.println("Destination validation passed");
    }
}
