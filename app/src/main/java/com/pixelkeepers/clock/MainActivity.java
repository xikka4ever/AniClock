package com.pixelkeepers.clock;
import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

public final class MainActivity extends Activity{
    private final int BG=Color.rgb(17,21,29),PANEL=Color.rgb(28,36,49),MINT=Color.rgb(163,225,213),WHITE=Color.rgb(238,240,245),MUTED=Color.rgb(176,186,202);
    private View preview;private Button exactButton;private TextView exactStatus;private String lastTime="";
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable previewTick=new Runnable(){@Override public void run(){render(false);handler.postDelayed(this,Math.max(100,60000-System.currentTimeMillis()%60000+50));}};
    private int dp(float n){return (int)(n*getResources().getDisplayMetrics().density+0.5f);}
    private GradientDrawable rounded(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    private TextView text(String value,float size,int color,boolean bold){TextView t=new TextView(this);t.setText(value);t.setTextColor(color);t.setTextSize(size);if(bold)t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));return t;}
    private void add(LinearLayout root,View v,int top){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(top);root.addView(v,lp);}
    private Button button(String label,int bg,int fg){Button b=new Button(this);b.setText(label);b.setAllCaps(false);b.setTextColor(fg);b.setTextSize(16);b.setBackground(rounded(bg,16));b.setMinHeight(dp(52));return b;}
    private void render(boolean force){
        if(preview==null)return;String time=ClockWidget.clockDigits();if(!force&&lastTime.equals(time))return;lastTime=time;
        for(int p=0;p<4;p++){ViewGroup slot=preview.findViewById(ClockWidget.SLOT[p]);slot.removeAllViews();getLayoutInflater().inflate(ClockWidget.layoutFor(time.charAt(p),ClockWidget.animationEnabled(this)),slot,true);}
    }
    private void updatePermission(){
        boolean exact=ClockWidget.canScheduleExact(this);exactButton.setVisibility(exact?View.GONE:View.VISIBLE);
        exactStatus.setText(exact?"Точное обновление времени разрешено.":"Разреши точные будильники в настройках Android, чтобы цифры менялись каждую минуту. Звуковых будильников не будет.");
    }
    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(BG);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(22),dp(48),dp(22),dp(32));scroll.addView(root);setContentView(scroll);
        add(root,text("Pixel Keepers",32,WHITE,true),0);add(root,text("Твои пиксельные часы",15,MUTED,false),8);
        FrameLayout card=new FrameLayout(this);card.setBackground(rounded(PANEL,22));card.setPadding(dp(10),dp(14),dp(10),dp(14));
        preview=getLayoutInflater().inflate(R.layout.widget_clock,card,false);card.addView(preview,new FrameLayout.LayoutParams(-1,dp(146),Gravity.CENTER));add(root,card,24);
        Switch animation=new Switch(this);animation.setText("Анимация персонажей");animation.setTextColor(WHITE);animation.setTextSize(17);animation.setChecked(ClockWidget.animationEnabled(this));animation.setPadding(dp(6),dp(10),dp(6),dp(10));add(root,animation,18);
        animation.setOnCheckedChangeListener((v,checked)->{getSharedPreferences(ClockWidget.PREFS,MODE_PRIVATE).edit().putBoolean(ClockWidget.ANIMATION,checked).apply();render(true);ClockWidget.refreshAll(this);});
        exactStatus=text("",14,MUTED,false);add(root,exactStatus,10);
        exactButton=button("Разрешить точное обновление",PANEL,MINT);add(root,exactButton,10);
        exactButton.setOnClickListener(v->{if(Build.VERSION.SDK_INT>=31){try{startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,Uri.parse("package:"+getPackageName())));}catch(Exception e){Toast.makeText(this,"Открой настройки приложения → Будильники и напоминания",Toast.LENGTH_LONG).show();}}});
        Button pin=button("Добавить на главный экран",MINT,BG);add(root,pin,24);
        pin.setOnClickListener(v->{AppWidgetManager m=AppWidgetManager.getInstance(this);boolean sent=m.isRequestPinAppWidgetSupported()&&m.requestPinAppWidget(new ComponentName(this,ClockWidget.class),null,null);if(!sent)Toast.makeText(this,"Удерживай главный экран → Виджеты → Pixel Keepers",Toast.LENGTH_LONG).show();});
        Button lock=button("Экран блокировки",PANEL,MINT);add(root,lock,14);lock.setOnClickListener(v->startActivity(new Intent(this,LockScreenSettingsActivity.class)));
        add(root,text("Анимация зависит от поддержки ViewFlipper лаунчером. Если кадры не воспроизводятся, можно отключить анимацию.",13,MUTED,false),18);
        render(true);
    }
    @Override protected void onResume(){super.onResume();updatePermission();render(true);ClockWidget.refreshAll(this);handler.removeCallbacks(previewTick);handler.post(previewTick);}
    @Override protected void onPause(){handler.removeCallbacks(previewTick);super.onPause();}
}
