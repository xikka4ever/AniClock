package io.github.xikka4ever.aniclock;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.Activity;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.view.accessibility.AccessibilityManager;
import android.widget.*;
import java.io.*;

public final class LockScreenSettingsActivity extends Activity {
    private final int BG=0xff11151d,PANEL=0xff202a37,MINT=0xffa3e1d5,WHITE=0xffeef0f5,MUTED=0xffb0baca;
    private LockConfig cfg;private LockClockView preview;private TextView status,position,wallStatus,dimPreviewStatus;
    private Switch enable,mask;private Button permission;private LinearLayout root;
    private SeekBar size,mw,mh,dim,zoom,wx,wy;
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private TextView text(String s,float sp,int color){TextView v=new TextView(this);v.setText(s);v.setTextSize(sp);v.setTextColor(color);return v;}
    private void add(View v,int top){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(top);root.addView(v,lp);}
    private Button button(String label){Button b=new Button(this);b.setText(label);b.setAllCaps(false);b.setTextColor(MINT);b.setTextSize(15);GradientDrawable d=new GradientDrawable();d.setColor(PANEL);d.setCornerRadius(dp(14));b.setBackground(d);b.setMinHeight(dp(48));return b;}
    private boolean serviceEnabled(){
        AccessibilityManager a=(AccessibilityManager)getSystemService(ACCESSIBILITY_SERVICE);
        for(AccessibilityServiceInfo i:a.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)){
            ComponentName n=ComponentName.unflattenFromString(i.getId());
            if(n!=null&&n.equals(new ComponentName(this,LockOverlayService.class)))return true;
        }
        return false;
    }
    private void updateStatus(){
        boolean ready=serviceEnabled();permission.setVisibility(ready?View.GONE:View.VISIBLE);
        status.setText(ready?"Сервис подключён. Заблокируй телефон и включи экран для проверки.":"Для экспериментальных часов нужен отдельный сервис специальных возможностей. Для распознавания шторки и возврата часов сервис проверяет видимость и положение системных элементов. Текст, пароли и уведомления не читаются. Касания не перехватываются.");
        wallStatus.setText(LockConfig.wallFile(this).exists()?"Изображение выбрано. Настрой затемнение и масштаб под реальные обои.":"Выбери ту же исходную картинку, что установлена на экран блокировки.");
        mask.setEnabled(LockConfig.wallFile(this).exists());
    }
    private void positionLabel(){
        position.setText(String.format(java.util.Locale.ROOT,"Положение: X %.0f%%   Y %.0f%%",cfg.get("x",.5f)*100,cfg.get("y",.40f)*100));
    }
    private void selectDimPreview(String key){
        if("dim".equals(key)||"dim_power_save".equals(key)){
            boolean saver="dim_power_save".equals(key);
            preview.setPreviewPowerSave(saver);
            if(dimPreviewStatus!=null)dimPreviewStatus.setText(saver?"Предпросмотр: энергосбережение":"Предпросмотр: обычный режим");
        }
    }
    private SeekBar slider(String title,String key,float min,float max,float def){
        TextView label=text("",14,MUTED);add(label,14);
        SeekBar bar=new SeekBar(this);bar.setMax(100);bar.setProgress(Math.round((cfg.get(key,def)-min)/(max-min)*100));add(bar,0);
        Runnable refresh=()->label.setText(title+"   "+Math.round(cfg.get(key,def)*100)+"%");
        refresh.run();
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar b,int progress,boolean user){if(user){cfg.put(key,min+(max-min)*progress/100f);selectDimPreview(key);refresh.run();preview.invalidate();}}
            public void onStartTrackingTouch(SeekBar b){selectDimPreview(key);}
            public void onStopTrackingTouch(SeekBar b){}
        });return bar;
    }
    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);cfg=new LockConfig(this);
        ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(BG);root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(22),dp(48),dp(22),dp(30));
        scroll.addView(root);setContentView(scroll);
        Button back=button("← Назад");back.setOnClickListener(v->finish());add(back,0);
        add(text("Экран блокировки",28,WHITE),14);
        add(text("Экспериментальный режим",14,MINT),4);
        enable=new Switch(this);enable.setText("Показывать часы при пробуждении");enable.setTextColor(WHITE);enable.setChecked(cfg.get("enabled",false));add(enable,14);
        enable.setOnCheckedChangeListener((v,b)->cfg.put("enabled",b));
        status=text("",14,MUTED);add(status,8);
        permission=button("Открыть настройки специальных возможностей");permission.setOnClickListener(v->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));add(permission,8);
        add(text("Предпросмотр — перетащи персонажей пальцем",15,WHITE),20);
        Rect s=LockConfig.screen(this);
        int width=Math.min(s.width()-dp(44),dp(260));int height=Math.round(width*(float)s.height()/s.width());
        preview=new LockClockView(this,s.width(),s.height(),new Rect(0,0,s.width(),s.height()),true);
        LinearLayout.LayoutParams pl=new LinearLayout.LayoutParams(width,height);pl.gravity=Gravity.CENTER_HORIZONTAL;pl.topMargin=dp(12);root.addView(preview,pl);
        position=text("",14,MUTED);add(position,6);preview.setChangeListener(this::positionLabel);positionLabel();
        LinearLayout presets=new LinearLayout(this);presets.setOrientation(LinearLayout.HORIZONTAL);
        Button auto=button("Авто · Pixel"),center=button("По центру");
        presets.addView(auto,new LinearLayout.LayoutParams(0,dp(48),1));LinearLayout.LayoutParams p2=new LinearLayout.LayoutParams(0,dp(48),1);p2.leftMargin=dp(8);presets.addView(center,p2);add(presets,8);
        auto.setOnClickListener(v->{cfg.position(.5f,.40f);positionLabel();preview.invalidate();});
        center.setOnClickListener(v->{cfg.position(.5f,.5f);positionLabel();preview.invalidate();});
        size=slider("Размер персонажей","size",.38f,.94f,.76f);
        add(text("Маскировка штатных часов",20,WHITE),24);
        wallStatus=text("",14,MUTED);add(wallStatus,6);
        Button choose=button("Выбрать изображение обоев");choose.setOnClickListener(v->{
            Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(i,41);
        });add(choose,8);
        mask=new Switch(this);mask.setText("Закрывать системные часы фрагментом обоев");mask.setTextColor(WHITE);mask.setChecked(cfg.get("mask",false)&&LockConfig.wallFile(this).exists());add(mask,12);
        mask.setOnCheckedChangeListener((v,b)->{cfg.put("mask",b);preview.invalidate();});
        mw=slider("Ширина маски","mw",.30f,.86f,.56f);
        mh=slider("Высота маски","mh",.12f,.36f,.28f);
        // Initialize the new preference once so each slider remains independent.
        if(!cfg.p.contains("dim_power_save"))cfg.put("dim_power_save",cfg.powerSaveDimDefault());
        dim=slider("Обычное затемнение","dim",0,1f,.34f);
        slider("Затемнение при энергосбережении","dim_power_save",0,1f,cfg.powerSaveDimDefault());
        dimPreviewStatus=text("Предпросмотр: системный режим",13,MUTED);add(dimPreviewStatus,5);
        zoom=slider("Масштаб обоев","zoom",1f,1.60f,1f);
        wx=slider("Сдвиг обоев по X","wx",-.30f,.30f,0f);
        wy=slider("Сдвиг обоев по Y","wy",-.30f,.30f,0f);
        add(text("Часы скрываются при открытии шторки, появлении уведомлений или медиаплеера на экране блокировки и автоматически возвращаются, когда они исчезают. При смещении системных часов вверх маска и персонажи становятся прозрачнее, фон осветляется. Слой не перехватывает касания; при вводе PIN и разблокировке скрывается сразу. На AOD не работает.",13,MUTED),18);
        Button reset=button("Сбросить положение и масштаб");reset.setOnClickListener(v->{cfg.reset();recreate();});add(reset,12);
        updateStatus();
    }
    @Override protected void onResume(){super.onResume();if(permission!=null)updateStatus();if(preview!=null)preview.setPreviewPowerSave(null);if(dimPreviewStatus!=null)dimPreviewStatus.setText("Предпросмотр: системный режим");}
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);if(request!=41||result!=RESULT_OK||data==null||data.getData()==null)return;
        Uri uri=data.getData();
        try{
            Bitmap bitmap;
            if(Build.VERSION.SDK_INT>=28){
                ImageDecoder.Source src=ImageDecoder.createSource(getContentResolver(),uri);
                bitmap=ImageDecoder.decodeBitmap(src,(decoder,info,source)->{int w=info.getSize().getWidth(),h=info.getSize().getHeight();float scale=Math.min(1f,3200f/Math.max(w,h));decoder.setTargetSize(Math.max(1,Math.round(w*scale)),Math.max(1,Math.round(h*scale)));decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);});
            }else{
                BitmapFactory.Options opt=new BitmapFactory.Options();opt.inJustDecodeBounds=true;
                try(InputStream in=getContentResolver().openInputStream(uri)){BitmapFactory.decodeStream(in,null,opt);}
                int sample=1;while(Math.max(opt.outWidth,opt.outHeight)/sample>3200)sample*=2;
                opt.inSampleSize=sample;opt.inJustDecodeBounds=false;
                try(InputStream in=getContentResolver().openInputStream(uri)){bitmap=BitmapFactory.decodeStream(in,null,opt);}
            }
            if(bitmap==null)throw new IOException("decode");
            File tmp=new File(getFilesDir(),"wallpaper.tmp");try(FileOutputStream out=new FileOutputStream(tmp)){if(!bitmap.compress(Bitmap.CompressFormat.PNG,100,out))throw new IOException("encode");}
            if(!tmp.renameTo(LockConfig.wallFile(this)))throw new IOException("save");
            bitmap.recycle();preview.reloadWall();updateStatus();mask.setChecked(true);
        }catch(Exception e){Toast.makeText(this,"Не удалось открыть изображение",Toast.LENGTH_LONG).show();}
    }
}
