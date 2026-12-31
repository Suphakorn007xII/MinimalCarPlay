package th.tq.car;

import java.util.Arrays;

/** Speaker-dependent phrase matching, not speaker authentication. 20 ms mono frames at 16 kHz. */
final class WakePattern {
    static final int FRAME=320;
    private static final int BANDS=16, MAX=110;
    private static final double[] coefficients=new double[BANDS*4];
    static {
        for(int i=0;i<coefficients.length;i++)
            coefficients[i]=2*Math.cos(2*Math.PI*(i+3)/FRAME);
    }
    private final byte[] phrase=new byte[MAX*BANDS];
    private int count,quiet,calibration=20;
    private double floor;
    private boolean overflow;

    byte[] feed(short[] frame) {
        double power=0;
        for(short sample:frame) power+=(double)sample*sample;
        double rms=Math.sqrt(power/FRAME);
        if(calibration>0) { floor+=rms/20;calibration--;return null; }
        if(rms<Math.max(80,floor*2.1)) {
            if(count==0 && !overflow) { floor=0.97*floor+0.03*rms;return null; }
            if(++quiet>=14) {
                int length=count-quiet+1;
                byte[] result=!overflow && length>=18?Arrays.copyOf(phrase,length*BANDS):null;
                count=quiet=0;overflow=false;
                return result;
            }
        } else quiet=0;
        if(count==MAX) overflow=true;
        if(!overflow) spectrum(frame,count++*BANDS);
        return null;
    }

    // Goertzel energies, pooled into bands. Remove overall level before comparing frames.
    private void spectrum(short[] frame,int offset) {
        double[] bands=new double[BANDS];
        for(int k=0;k<coefficients.length;k++) {
            double c=coefficients[k],p=0,q=0;
            for(short sample:frame) {
                double v=sample+c*p-q;
                q=p;p=v;
            }
            bands[k/4]+=p*p+q*q-c*p*q;
        }
        double mean=0;
        for(int i=0;i<BANDS;i++) mean+=(bands[i]=Math.log1p(bands[i]))/BANDS;
        for(int i=0;i<BANDS;i++) phrase[offset+i]=(byte)Math.max(-127,Math.min(127,Math.round((bands[i]-mean)*12)));
    }

    // Bounded dynamic time warping tolerates changes in speaking speed.
    static double distance(byte[] a,byte[] b) {
        int n=a.length/BANDS,m=b.length/BANDS;
        if(n<18 || m<18 || n>MAX || m>MAX || Math.abs(n-m)>Math.max(n,m)*0.4) return Double.POSITIVE_INFINITY;
        double[] prev=new double[m+1],row=new double[m+1];
        Arrays.fill(prev,Double.POSITIVE_INFINITY);prev[0]=0;
        for(int i=1;i<=n;i++) {
            Arrays.fill(row,Double.POSITIVE_INFINITY);
            for(int j=Math.max(1,i*m/n-10);j<=Math.min(m,i*m/n+10);j++) {
                int sum=0;
                for(int k=0;k<BANDS;k++) {
                    int d=a[(i-1)*BANDS+k]-b[(j-1)*BANDS+k];
                    sum+=d*d;
                }
                row[j]=sum+Math.min(prev[j-1],Math.min(prev[j],row[j-1]));
            }
            double[] swap=prev;prev=row;row=swap;
        }
        return Math.sqrt(prev[m]/(BANDS*Math.max(n,m)))/12;
    }

    static boolean matches(byte[] input,byte[][] samples) {
        double[] distances=new double[3];
        for(int i=0;i<3;i++) distances[i]=distance(samples[i],samples[(i+1)%3]);
        Arrays.sort(distances);
        double limit=Math.min(1.65,Math.max(0.8,distances[1]*1.2));
        int votes=0;
        for(byte[] sample:samples) if(distance(input,sample)<=limit) votes++;
        return votes>=2;
    }
}
