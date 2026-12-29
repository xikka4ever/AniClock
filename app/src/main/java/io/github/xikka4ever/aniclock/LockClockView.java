package io.github.xikka4ever.aniclock;

import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.os.PowerManager;
import android.view.MotionEvent;
import android.view.View;

final class LockClockView extends View {
    private static final int[][] TIMES={
        {500,200,100,100,200,500,200,100,100,200},{500,200,100,200,100,200,100,200,100},
        {500,200,100,200,100,100,100,100,200},{500,100,200,500,100,200,500,100,200,500,100,200},
        {100,100,100,100,100,100,100,100,100,100},{500,200,200,100,500,200,500,100},
        {100,100,200,100,100,100,100,200,100},{1000,200,200,1000,200,1000,200,1000,200},
        {2000,100,200,200,100,500},{2000,100,1000,100,2000,200,1000,100}};
    private final Bitmap[][] frames=new Bitmap[10][];
    private final LockConfig cfg;
    private final PowerManager power;
    private Boolean previewPowerSave;
    private final int sw,sh; private final Rect window;private final boolean preview;
    private final Paint pixel=new Paint(),smooth=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG),guide=new Paint(Paint.ANTI_ALIAS_FLAG);
    private Bitmap wall;
    private float drawScale,drawX,drawY;
    private boolean moving;
    private float offsetY,swipeProgress;
    private Runnable change;
    private final long started=SystemClock.uptimeMillis();
    LockClockView(Context c,int screenWidth,int screenHeight,Rect region,boolean isPreview){
        super(c);cfg=new LockConfig(c);power=(PowerManager)c.getSystemService(Context.POWER_SERVICE);sw=screenWidth;sh=screenHeight;window=new Rect(region);preview=isPreview;
        pixel.setFilterBitmap(false);wall=LockConfig.wall(c);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }
    void setOverlayRegion(Rect region,float shift){window.set(region);offsetY=shift;invalidate();}
    void setSwipeProgress(float progress){swipeProgress=LockConfig.clamp(progress,0,1);invalidate();}
    void setPreviewPowerSave(Boolean mode){
        if(preview){previewPowerSave=mode;invalidate();}
    }
    void reloadWall(){if(wall!=null)wall.recycle();wall=LockConfig.wall(getContext());invalidate();}
    void setChangeListener(Runnable r){change=r;}
    private Bitmap image(int digit,int frame){
        if(frames[digit]==null)frames[digit]=new Bitmap[TIMES[digit].length];
        if(frames[digit][frame]==null){
            int id=getResources().getIdentifier("digit_"+digit+"_frame_"+frame,"drawable",getContext().getPackageName());
            BitmapFactory.Options opts=new BitmapFactory.Options();opts.inScaled=false;
            frames[digit][frame]=BitmapFactory.decodeResource(getResources(),id,opts);
        }
        return frames[digit][frame];
    }
    private int frame(int n,long elapsed){
        if(!ClockWidget.animationEnabled(getContext()))return 0;
        int sum=0;for(int v:TIMES[n])sum+=v;
        long t=elapsed%sum;for(int i=0;i<TIMES[n].length;i++){t-=TIMES[n][i];if(t<0)return i;}return 0;
    }
    private void wallpaper(Canvas c){
        c.drawColor(Color.rgb(29,36,50));
        if(wall!=null){
            float z=Math.max((float)sw/wall.getWidth(),(float)sh/wall.getHeight())*cfg.get("zoom",1f);
            float ww=wall.getWidth()*z,hh=wall.getHeight()*z;
            float left=(sw-ww)/2+sw*cfg.get("wx",0),top=(sh-hh)/2+sh*cfg.get("wy",0);
            left=LockConfig.clamp(left,sw-ww,0);top=LockConfig.clamp(top,sh-hh,0);
            c.drawBitmap(wall,null,new RectF(left,top,left+ww,top+hh),smooth);
        }
        boolean powerSave=preview&&previewPowerSave!=null?previewPowerSave:power!=null&&power.isPowerSaveMode();
        float dim=cfg.wallpaperDim(powerSave);
        if(!preview)dim=LockConfig.clamp(dim-cfg.get("swipeBrighten",.14f)*swipeProgress,0,1);
        int alpha=Math.round(dim*255);
        c.drawColor(Color.argb(alpha,0,0,0));
    }
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);c.save();
        if(preview){
            drawScale=Math.min((float)getWidth()/sw,(float)getHeight()/sh);
            drawX=(getWidth()-sw*drawScale)/2;drawY=(getHeight()-sh*drawScale)/2;
            c.translate(drawX,drawY);c.scale(drawScale,drawScale);c.clipRect(0,0,sw,sh);wallpaper(c);
        }else{c.translate(-window.left,-window.top);}
        RectF m=cfg.mask(sw,sh),r=cfg.clock(sw,sh);
        if(!preview){m.offset(0,offsetY);r.offset(0,offsetY);}
        if(!preview&&wall!=null&&cfg.get("mask",false)){c.save();c.clipRect(m);wallpaper(c);c.restore();}
        if(preview&&cfg.get("mask",false)){
            guide.setColor(0xA0A3E1D5);guide.setStyle(Paint.Style.STROKE);guide.setStrokeWidth(3/drawScale);
            c.drawRect(m,guide);guide.setStyle(Paint.Style.FILL);
        }
        String time=ClockWidget.clockDigits();float unit=r.width()/192f;
        long elapsed=SystemClock.uptimeMillis()-started;
        for(int i=0;i<4;i++){
            int n=time.charAt(i)-'0';Bitmap b=image(n,frame(n,elapsed));
            float x=r.left+(45*i+(i>=2?12:0))*unit;
            if(b!=null)c.drawBitmap(b,null,new RectF(x,r.top,x+45*unit,r.bottom),pixel);
        }
        pixel.setColor(Color.WHITE);float cx=r.left+96*unit;
        c.drawRect(cx-2*unit,r.top+40*unit,cx+2*unit,r.top+44*unit,pixel);
        c.drawRect(cx-2*unit,r.top+56*unit,cx+2*unit,r.top+60*unit,pixel);
        if(preview&&moving){
            guide.setColor(0xB0A3E1D5);guide.setStrokeWidth(1.5f/drawScale);
            c.drawLine(sw*.5f,0,sw*.5f,sh,guide);
            c.drawLine(0,sh*.40f,sw,sh*.40f,guide);
        }
        c.restore();
        if(isShown()&&getWindowVisibility()==VISIBLE)postInvalidateDelayed(ClockWidget.animationEnabled(getContext())?100:1000);
    }
    @Override public boolean onTouchEvent(MotionEvent event){
        if(!preview||drawScale<=0)return false;
        switch(event.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                moving=true;getParent().requestDisallowInterceptTouchEvent(true);break;
            case MotionEvent.ACTION_MOVE:break;
            case MotionEvent.ACTION_UP:case MotionEvent.ACTION_CANCEL:
                moving=false;getParent().requestDisallowInterceptTouchEvent(false);performClick();break;
            default:return true;
        }
        if(event.getActionMasked()!=MotionEvent.ACTION_CANCEL){
            float x=(event.getX()-drawX)/(drawScale*sw),y=(event.getY()-drawY)/(drawScale*sh);
            if(Math.abs(x-.5f)<.02f)x=.5f;if(Math.abs(y-.40f)<.02f)y=.40f;
            cfg.position(x,y);if(change!=null)change.run();
        }
        invalidate();return true;
    }
    @Override public boolean performClick(){super.performClick();return true;}
}
