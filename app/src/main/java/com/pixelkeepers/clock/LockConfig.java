package com.pixelkeepers.clock;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.Build;
import android.util.DisplayMetrics;
import android.view.WindowManager;
import java.io.File;

final class LockConfig {
    static final String PREFS="lock_screen_clock";
    static final String WALL="lock_wallpaper.png";
    final SharedPreferences p;
    LockConfig(Context c){p=c.getSharedPreferences(PREFS,Context.MODE_PRIVATE);}
    float get(String key,float def){return p.getFloat(key,def);}
    boolean get(String key,boolean def){return p.getBoolean(key,def);}
    void put(String key,float value){p.edit().putFloat(key,value).apply();}
    void put(String key,boolean value){p.edit().putBoolean(key,value).apply();}
    void position(float x,float y){p.edit().putFloat("x",clamp(x,.25f,.75f)).putFloat("y",clamp(y,.28f,.51f)).apply();}
    void reset(){p.edit().putFloat("x",.5f).putFloat("y",.40f).putFloat("size",.76f).putFloat("mw",.56f).putFloat("mh",.28f).apply();}
    void screenshotPreset(){
        p.edit().putFloat("x",.50f).putFloat("y",.40f)
            .putFloat("size",.94f).putFloat("mw",.86f).putFloat("mh",.32f)
            .putFloat("dim",.50f).putFloat("zoom",1.10f)
            .putFloat("wx",0f).putFloat("wy",0f).putBoolean("mask",true).apply();
    }
    static float clamp(float x,float min,float max){return Math.max(min,Math.min(max,x));}
    static File wallFile(Context c){return new File(c.getFilesDir(),WALL);}
    static Bitmap wall(Context c){return BitmapFactory.decodeFile(wallFile(c).getAbsolutePath());}
    static Rect screen(Context c){
        WindowManager wm=(WindowManager)c.getSystemService(Context.WINDOW_SERVICE);
        if(Build.VERSION.SDK_INT>=30){Rect b=wm.getMaximumWindowMetrics().getBounds();return new Rect(0,0,b.width(),b.height());}
        DisplayMetrics dm=new DisplayMetrics();wm.getDefaultDisplay().getRealMetrics(dm);return new Rect(0,0,dm.widthPixels,dm.heightPixels);
    }
    RectF clock(int w,int h){
        float width=Math.min(w*get("size",.76f),h*.24f*1.92f),height=width/1.92f;
        return centered(w,h,width,height);
    }
    RectF mask(int w,int h){return centered(w,h,w*get("mw",.56f),h*get("mh",.28f));}
    private RectF centered(int w,int h,float width,float height){
        // Never allow this decorative overlay into the status bar, fingerprint or navigation area.
        float cx=clamp(w*get("x",.5f),width/2,w-width/2);
        float cy=clamp(h*get("y",.40f),h*.14f+height/2,h*.66f-height/2);
        return new RectF(cx-width/2,cy-height/2,cx+width/2,cy+height/2);
    }
    Rect region(int w,int h,boolean maskAvailable){
        RectF r=clock(w,h);if(maskAvailable&&get("mask",false))r.union(mask(w,h));
        Rect out=new Rect();r.roundOut(out);return out;
    }
}
