package th.tq.car;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.SystemClock;
import android.widget.ImageView;
import java.time.LocalTime;

/** Art and motion share a 1600 x 800 coordinate system, cropped like a photo. */
final class LakeWallpaper extends ImageView {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final RectF cloudRect=new RectF();
    private final Path wings=new Path();
    private final long epoch=SystemClock.uptimeMillis();
    private boolean automatic,motion,visible;
    private LakeTime scene;
    private Bitmap landscape,dusk,cloudA,cloudB;
    private int blend;

    LakeWallpaper(Context context) {
        super(context);
        setScaleType(ScaleType.CENTER_CROP);
    }

    void mode(boolean auto,boolean moving) {
        automatic=auto;
        motion=moving;
        if(auto) {
            setImageDrawable(null);
            tick();
        } else {
            landscape=dusk=cloudA=cloudB=null;
            scene=null;
        }
        invalidate();
    }

    private Bitmap decode(int resource) {
        return BitmapFactory.decodeResource(getResources(),resource);
    }

    // The existing Home clock ticks even when animations are disabled.
    void tick() {
        if(!automatic || !visible) return;
        LocalTime now=LocalTime.now();
        LakeTime next=LakeTime.at(now);
        int alpha=LakeTime.duskAlpha(now);
        if(scene==next && blend==alpha) return;
        if(scene!=next) {
            scene=next;
            switch(scene) {
                case MORNING: landscape=decode(R.drawable.lake_morning);break;
                case DAY: landscape=decode(R.drawable.lake_day);break;
                case EVENING: landscape=decode(R.drawable.lake_evening);break;
                case NIGHT: landscape=dusk!=null?dusk:decode(R.drawable.lake_night);break;
            }
            if(cloudA==null) {
                cloudA=decode(R.drawable.drift_0);
                cloudB=decode(R.drawable.drift_1);
            }
        }
        blend=alpha;
        if(blend==0) dusk=null;
        else if(dusk==null) dusk=decode(R.drawable.lake_night);
        invalidate();
    }

    @Override public void onVisibilityAggregated(boolean shown) {
        super.onVisibilityAggregated(shown);
        visible=shown;
        if(shown) { tick();invalidate(); }
    }

    @Override protected void onDraw(Canvas canvas) {
        if(!automatic || landscape==null) { super.onDraw(canvas);return; }
        float scale=Math.max(getWidth()/1600f,getHeight()/800f);
        int saved=canvas.save();
        canvas.translate((getWidth()-1600*scale)/2,(getHeight()-800*scale)/2);
        canvas.scale(scale,scale);
        canvas.drawBitmap(landscape,0,0,null);
        if(dusk!=null) {
            paint.setAlpha(blend);
            canvas.drawBitmap(dusk,0,0,paint);
        }
        boolean animate=motion && ValueAnimator.areAnimatorsEnabled();
        float t=animate?(SystemClock.uptimeMillis()-epoch)%86400000L/1000f:0;
        float night=scene==LakeTime.NIGHT?1:blend/255f;
        float daylight=1-night;
        cloud(canvas,cloudA,(800+t*7)%2200-560,58,515,daylight);
        cloud(canvas,cloudB,(1630+t*5)%2200-560,135,425,daylight);
        cloud(canvas,cloudA,(2050+t*9)%2200-560,12,315,daylight);
        if(daylight>0) birds(canvas,t,daylight);
        if(animate && night>0) stars(canvas,t,night);
        canvas.restoreToCount(saved);
        if(visible && animate) postInvalidateDelayed(50);
    }

    private void cloud(Canvas c,Bitmap cloud,float x,float y,float width,float daylight) {
        cloudRect.set(x,y,x+width,y+width*.285f);
        paint.setAlpha((int)(24+daylight*(scene==LakeTime.DAY?145:82)));
        c.drawBitmap(cloud,null,cloudRect,paint);
    }

    private void birds(Canvas c,float t,float daylight) {
        float x=(t*35+535)%1970-170;
        paint.setColor(0xff112c44);
        paint.setAlpha((int)(daylight*212));
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2.7f);
        paint.setStrokeCap(Paint.Cap.ROUND);
        for(int i=0;i<5;i++) {
            int row=(i+1)/2;
            float bx=x-row*44-i*3,by=168+(i%2==0?1:-1)*row*18+16*(float)Math.sin(t*.39+i*.24);
            float width=14-i*1.3f,flap=width*(float)Math.sin(t*5+i)*.45f;
            wings.rewind();
            wings.moveTo(bx-width,by-flap);
            wings.quadTo(bx-width*.4f,by-flap-3,bx,by+3);
            wings.quadTo(bx+width*.4f,by-flap-3,bx+width,by-flap);
            c.drawPath(wings,paint);
        }
        paint.setStyle(Paint.Style.FILL);
    }

    private void stars(Canvas c,float t,float night) {
        paint.setColor(0xffdbf6ff);
        for(int i=0;i<26;i++) {
            paint.setAlpha((int)(night*(137+90*Math.sin(t*(1+i%3*.28)+i))));
            c.drawCircle(140+i*397%1320,48+i*83%175,i%3==0?1.9f:1.2f,paint);
        }
        float phase=(t+20)%27;
        if(phase>=1.55f) return;
        float x=895+((int)((t+20)/27)%3)*190-phase*244,y=50+phase*124;
        float fade=(float)Math.sin(phase*Math.PI/1.55)*night;
        paint.setStrokeWidth(2);
        for(int i=0;i<20;i++) {
            paint.setAlpha((int)(fade*(190-i*9)));
            c.drawLine(x+i*6,y-i*3,x+i*6+6,y-i*3-3,paint);
        }
        paint.setAlpha((int)(fade*240));
        c.drawCircle(x,y,2.6f,paint);
    }
}
