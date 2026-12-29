package io.github.xikka4ever.aniclock;
import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.widget.RemoteViews;
import java.util.Calendar;
import java.util.Locale;

public final class ClockWidget extends AppWidgetProvider {
    static final String PREFS="keeper_settings", ANIMATION="animation";
    private static final String ACTION_TICK="io.github.xikka4ever.aniclock.MINUTE_TICK";
    static final int[] SLOT={R.id.slot_0,R.id.slot_1,R.id.slot_2,R.id.slot_3};
    private static final int[] ANIMATED={R.layout.digit_0_animated,R.layout.digit_1_animated,R.layout.digit_2_animated,R.layout.digit_3_animated,R.layout.digit_4_animated,R.layout.digit_5_animated,R.layout.digit_6_animated,R.layout.digit_7_animated,R.layout.digit_8_animated,R.layout.digit_9_animated};
    private static final int[] STATIC={R.layout.digit_0_static,R.layout.digit_1_static,R.layout.digit_2_static,R.layout.digit_3_static,R.layout.digit_4_static,R.layout.digit_5_static,R.layout.digit_6_static,R.layout.digit_7_static,R.layout.digit_8_static,R.layout.digit_9_static};
    static boolean animationEnabled(Context c){return c.getSharedPreferences(PREFS,Context.MODE_PRIVATE).getBoolean(ANIMATION,true);}
    static String clockDigits(){Calendar t=Calendar.getInstance();return String.format(Locale.ROOT,"%02d%02d",t.get(Calendar.HOUR_OF_DAY),t.get(Calendar.MINUTE));}
    static int layoutFor(char d,boolean animated){return (animated?ANIMATED:STATIC)[d-'0'];}
    static boolean canScheduleExact(Context c){return Build.VERSION.SDK_INT<31||((AlarmManager)c.getSystemService(Context.ALARM_SERVICE)).canScheduleExactAlarms();}
    private static int[] ids(Context c){return AppWidgetManager.getInstance(c).getAppWidgetIds(new ComponentName(c,ClockWidget.class));}
    private static PendingIntent tickIntent(Context c){return PendingIntent.getBroadcast(c,1,new Intent(c,ClockWidget.class).setAction(ACTION_TICK),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);}
    static void schedule(Context c){
        AlarmManager alarms=(AlarmManager)c.getSystemService(Context.ALARM_SERVICE);
        PendingIntent tick=tickIntent(c);alarms.cancel(tick);
        if(ids(c).length==0)return;
        long next=(System.currentTimeMillis()/60000L+1)*60000L+100L;
        // Non-wakeup: avoid waking a sleeping phone just to update the clock.
        try{if(canScheduleExact(c))alarms.setExact(AlarmManager.RTC,next,tick);else alarms.set(AlarmManager.RTC,next,tick);}
        catch(SecurityException revoked){alarms.set(AlarmManager.RTC,next,tick);}
    }
    static void update(Context c,AppWidgetManager m,int id){
        String time=clockDigits();boolean animate=animationEnabled(c);
        RemoteViews views=new RemoteViews(c.getPackageName(),R.layout.widget_clock);
        for(int pos=0;pos<4;pos++){
            views.removeAllViews(SLOT[pos]);
            views.addView(SLOT[pos],new RemoteViews(c.getPackageName(),layoutFor(time.charAt(pos),animate)));
        }
        views.setContentDescription(R.id.widget_root,"Время "+time.substring(0,2)+":"+time.substring(2));
        Intent launch=new Intent(c,MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent click=PendingIntent.getActivity(c,id,launch,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        views.setOnClickPendingIntent(R.id.widget_root,click);m.updateAppWidget(id,views);
    }
    static void refreshAll(Context c){AppWidgetManager m=AppWidgetManager.getInstance(c);for(int id:ids(c))update(c,m,id);schedule(c);}
    @Override public void onUpdate(Context c,AppWidgetManager m,int[] widgetIds){for(int id:widgetIds)update(c,m,id);schedule(c);}
    @Override public void onAppWidgetOptionsChanged(Context c,AppWidgetManager m,int id,Bundle options){update(c,m,id);schedule(c);}
    @Override public void onDisabled(Context c){((AlarmManager)c.getSystemService(Context.ALARM_SERVICE)).cancel(tickIntent(c));}
    @Override public void onReceive(Context c,Intent i){
        super.onReceive(c,i);String a=i.getAction();
        if(ACTION_TICK.equals(a)||Intent.ACTION_BOOT_COMPLETED.equals(a)||Intent.ACTION_TIME_CHANGED.equals(a)||Intent.ACTION_TIMEZONE_CHANGED.equals(a)||Intent.ACTION_MY_PACKAGE_REPLACED.equals(a)||"android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED".equals(a))refreshAll(c);
    }
}
