package th.tq.car;

import java.util.Random;

public final class WakePatternCheck {
    // Synthetic voiced segments exercise endpointing, level and timing, not real speech accuracy.
    private static byte[] phrase(int[] frequencies,int length,int gain) {
        WakePattern detector=new WakePattern();
        Random random=new Random(42);
        short[] frame=new short[WakePattern.FRAME];
        for(int i=-25;i<length*frequencies.length+20;i++) {
            for(int j=0;j<frame.length;j++) {
                double value=random.nextGaussian()*12;
                if(i>=0 && i<length*frequencies.length) {
                    double phase=frequencies[i/length]*2*Math.PI*j/16000;
                    value+=gain*(Math.sin(phase)+0.4*Math.sin(2*phase));
                }
                frame[j]=(short)value;
            }
            byte[] sample=detector.feed(frame);
            if(sample!=null) return sample;
        }
        return null;
    }
    public static void main(String[] args) {
        int[] tones={400,850,550,1300};
        byte[][] examples={phrase(tones,10,900),phrase(tones,11,1300),phrase(tones,12,1100)};
        assert WakePattern.matches(phrase(tones,13,800),examples);
        assert !WakePattern.matches(phrase(new int[]{1300,550,850,400},11,1000),examples);
        assert phrase(tones,3,900)==null;
        assert phrase(tones,40,900)==null;
        assert phrase(tones,10,0)==null;
        System.out.println("Synthetic wake patterns passed");
    }
}
