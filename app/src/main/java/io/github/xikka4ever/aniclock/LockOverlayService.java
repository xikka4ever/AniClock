package io.github.xikka4ever.aniclock;

import android.accessibilityservice.AccessibilityService;
import android.animation.ValueAnimator;
import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.app.KeyguardManager;
import android.content.*;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.os.*;
import android.view.Gravity;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.animation.DecelerateInterpolator;
import java.util.ArrayDeque;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class LockOverlayService extends AccessibilityService {
    private static final long POLL_MS=80, VISIBLE_POLL_MS=120, MIN_SCAN_GAP_MS=45;
    private final Handler h=new Handler(Looper.getMainLooper());
    private ExecutorService scanner;
    private WindowManager wm;
    private LockClockView overlay,cachedView;
    private Rect cachedScreen;
    private long cachedWallModified=-1,cachedWallSize=-1;
    private WindowManager.LayoutParams params;
    private Rect screenBounds,baseRegion;
    private LockConfig cfg;
    private boolean registered=false,scanning=false,awake=false,rescanRequested=false;
    private int revision=0;
    private long blockedUntil=0,lastConfirmedAt=0,lastScanAt=0,wakeDeadline=0;
    private String anchorId="";
    private int anchorRestY=0;
    private float offsetY=0,opacity=0,swipeProgress=0;
    private float goalY=0,goalOpacity=0,goalProgress=0;
    private boolean goalRemove=false;
    private ValueAnimator motion;

    private final Runnable poll=new Runnable(){
        @Override public void run(){
            if(!eligible()){
                hideClock();
                if(awake&&registered&&cfg.get("enabled",false))
                    h.postDelayed(this,SystemClock.uptimeMillis()<wakeDeadline?POLL_MS:350);
                return;
            }
            if(overlay!=null&&SystemClock.uptimeMillis()-lastConfirmedAt>600)hideClock();
            long now=SystemClock.uptimeMillis();
            long earliest=Math.max(blockedUntil,lastScanAt+MIN_SCAN_GAP_MS);
            if(!scanning&&scanner!=null&&now<earliest){
                h.postDelayed(this,Math.min(POLL_MS,earliest-now));
                return;
            }
            if(!scanning&&scanner!=null){
                scanning=true;lastScanAt=now;rescanRequested=false;
                final int token=revision;
                scanner.execute(()->{
                    Snapshot result;
                    try{result=inspectSystemUi();}catch(RuntimeException ex){result=new Snapshot();}
                    final Snapshot snapshot=result;
                    h.post(()->{
                        scanning=false;
                        if(token==revision&&eligible()&&SystemClock.uptimeMillis()>=blockedUntil)apply(snapshot);
                        else if(!eligible())hideClock();
                        if(rescanRequested&&eligible()){h.removeCallbacks(poll);h.post(poll);}
                    });
                });
            }
            h.postDelayed(this,overlay==null||motion!=null?POLL_MS:VISIBLE_POLL_MS);
        }
    };
    private final BroadcastReceiver screen=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent i){
            revision++;blockedUntil=0;rescanRequested=false;h.removeCallbacks(poll);hideClock();resetAnchor();
            awake=Intent.ACTION_SCREEN_ON.equals(i.getAction());
            if(awake){wakeDeadline=SystemClock.uptimeMillis()+1500;h.post(poll);}
        }
    };
    @Override protected void onServiceConnected(){
        super.onServiceConnected();wm=(WindowManager)getSystemService(WINDOW_SERVICE);cfg=new LockConfig(this);
        if(scanner==null||scanner.isShutdown())scanner=Executors.newSingleThreadExecutor();
        if(!registered){
            IntentFilter f=new IntentFilter();f.addAction(Intent.ACTION_SCREEN_ON);f.addAction(Intent.ACTION_SCREEN_OFF);f.addAction(Intent.ACTION_USER_PRESENT);
            if(Build.VERSION.SDK_INT>=33)registerReceiver(screen,f,Context.RECEIVER_NOT_EXPORTED);else registerReceiver(screen,f);
            registered=true;
            cfg.p.registerOnSharedPreferenceChangeListener(changes);
        }
        awake=((PowerManager)getSystemService(POWER_SERVICE)).isInteractive();
        wakeDeadline=SystemClock.uptimeMillis()+1500;
        resetAnchor();h.removeCallbacks(poll);h.post(poll);
    }
    private final SharedPreferences.OnSharedPreferenceChangeListener changes=(p,key)->{
        h.post(()->{revision++;hideClock();clearViewCache();resetAnchor();h.removeCallbacks(poll);if(awake&&registered)h.post(poll);});
    };
    private boolean eligible(){
        if(!registered||!awake||cfg==null||!cfg.get("enabled",false))return false;
        KeyguardManager k=(KeyguardManager)getSystemService(KEYGUARD_SERVICE);
        PowerManager p=(PowerManager)getSystemService(POWER_SERVICE);
        return k.isKeyguardLocked()&&p.isInteractive();
    }

    // Only SystemUI view identifiers, visibility, and clock bounds are examined.
    // No text, descriptions, passwords, notification content, screenshots or touch input.
    private static final class Snapshot {
        boolean lock,blocked,shade,obstructed,complete;
        String anchor="";
        int y=0,priority=0;
        void observe(String id,Rect b,int p){
            if(p>priority&&!b.isEmpty()){anchor=id;y=b.centerY();priority=p;}
        }
    }
    private static String idName(String raw){
        if(raw==null)return "";
        int slash=raw.lastIndexOf('/');
        return (slash>=0?raw.substring(slash+1):raw).toLowerCase(Locale.ROOT);
    }
    private static boolean shadeId(String id){
        switch(id){
            case "quick_settings_panel":case "quick_qs_panel":case "qs_panel":
            case "settings_button":case "tile_label":case "header_label":
            case "split_shade_status_bar":case "notification_shade_shortcut":
            case "qs_footer":case "qs_footer_actions":
            case "element:quicksettingscontent":case "element:notificationshade":
            case "element:quicksettings":case "element:qscontent":case "element:shadecontent":
                return true;
            default:return false;
        }
    }
    private static boolean blockedId(String id){
        switch(id){
            case "global_actions_container":
            case "keyguard_host_view":case "keyguard_security_container":
            case "keyguard_security_container_flipper":case "keyguard_bouncer":
            case "keyguard_pin_view":case "keyguard_password_view":case "keyguard_pattern_view":
            case "pinentry":case "pin_entry":case "passwordentry":case "password_entry":case "lockpatternview":
            case "bouncer_root":case "element:bouncerbackground":case "element:bouncercontent":
                return true;
            default:return false;
        }
    }
    private static int anchorPriority(String id){
        switch(id){
            case "lockscreen_clock_view_large":case "animatable_clock_view_large":
            case "large_clock":case "element:largeclock":case "element:lockscreenlargeclock":return 5;
            case "lockscreen_clock_view":case "animatable_clock_view":case "keyguard_clock_view":
            case "element:lockscreenclock":case "element:smallclock":case "element:lockscreentime":return 4;
            case "keyguard_clock_container":case "keyguard_status_view":case "element:lockscreenclockandsmartspace":return 3;
            case "keyguard_status_area":case "keyguard_slice_view":case "element:lockscreensmartspace":return 2;
            default:return 0;
        }
    }
    private static boolean lockMarker(String id){
        switch(id){
            case "keyguard_indication_text_bottom":case "keyguard_indication_text":
            case "keyguard_carrier_text":case "keyguard_owner_info":
            case "left_button":case "right_button":case "camera_button":case "lock_clock_blur":
            case "keyguard_bottom_area":case "keyguard_bottom_area_view":
            case "element:lockscreencontent":case "element:lockscreenbottomarea":return true;
            default:return false;
        }
    }
    // Match structural SystemUI nodes, not notification text, sender or media metadata.
    private static boolean notificationRow(String id,AccessibilityNodeInfo node){
        if(id.equals("expandablenotificationrow")||id.equals("expandable_notification_row")
                ||id.equals("notification_row")||id.equals("element:notificationrow"))return true;
        CharSequence cls=node.getClassName();
        return cls!=null&&cls.toString().endsWith("ExpandableNotificationRow");
    }
    private static boolean mediaCard(String id){
        switch(id){
            case "qs_media_controls":case "media_session_view":case "media_player":
            case "actionplaypause":case "media_progress_bar":
                return true;
            default:return false;
        }
    }
    private static boolean compactNotificationIcons(String id){
        switch(id){
            case "aod_notification_icon_container":
            case "keyguard_notification_icon_container":
            case "lockscreen_notification_icon_container":
            case "notification_shelf_icons":case "shelf_icons":
            case "element:lockscreennotificationicons":case "element:notificationicons":
                return true;
            default:return false;
        }
    }
    private static boolean visibleBounds(AccessibilityNodeInfo node){
        if(!node.isVisibleToUser())return false;
        Rect bounds=new Rect();node.getBoundsInScreen(bounds);
        return !bounds.isEmpty();
    }
    // Empty icon/media containers can persist on a clean lockscreen. Only count
    // an actually visible child, and do not traverse into that child's content.
    private static boolean hasVisibleChild(AccessibilityNodeInfo node){
        for(int i=0;i<node.getChildCount()&&i<350;i++){
            AccessibilityNodeInfo child=node.getChild(i);
            if(child==null)continue;
            try{if(isSystemUi(child)&&visibleBounds(child))return true;}
            finally{child.recycle();}
        }
        return false;
    }
    private static boolean isSystemUi(AccessibilityNodeInfo node){
        return node!=null&&"com.android.systemui".contentEquals(node.getPackageName()==null?"":node.getPackageName());
    }
    private Snapshot inspectSystemUi(){
        Snapshot result=new Snapshot();
        AccessibilityNodeInfo root=getRootInActiveWindow();
        if(root==null)return result;
        ArrayDeque<AccessibilityNodeInfo> queue=new ArrayDeque<>();
        queue.add(root);
        try{
            int visited=0;
            while(!queue.isEmpty()&&visited++<350){
                AccessibilityNodeInfo n=queue.removeFirst();
                try{
                    if(!isSystemUi(n))continue;
                    String id=idName(n.getViewIdResourceName());
                    boolean row=notificationRow(id,n);
                    boolean media=mediaCard(id);
                    boolean icons=compactNotificationIcons(id);
                    if(n.isVisibleToUser()){
                        if(((row||media)&&visibleBounds(n))||
                                ((icons||id.equals("media_carousel"))&&visibleBounds(n)&&hasVisibleChild(n))){
                            result.obstructed=true;return result;
                        }
                        if(blockedId(id)){result.blocked=true;return result;}
                        if(shadeId(id)){result.shade=true;return result;}
                        int p=anchorPriority(id);
                        if(p>0){
                            Rect b=new Rect();n.getBoundsInScreen(b);
                            result.lock=true;result.observe(id,b,p);
                        }else if(lockMarker(id))result.lock=true;
                    }
                    // Scan the notification stack for visible rows, but never descend
                    // into an individual notification, its group, or a media card.
                    if(row||media||icons||id.equals("notification_children_container")
                            ||id.equals("notification_content")||id.equals("notification_content_view"))continue;
                    for(int i=0;i<n.getChildCount();i++){
                        if(queue.size()>=350){return result;}
                        AccessibilityNodeInfo child=n.getChild(i);
                        if(child!=null)queue.addLast(child);
                    }
                }finally{n.recycle();}
            }
            result.complete=queue.isEmpty();
            return result;
        }finally{while(!queue.isEmpty())queue.removeFirst().recycle();}
    }
    private void apply(Snapshot s){
        // Never animate across authentication, an unrecognized screen, or loss of UI access.
        if(s.shade||s.obstructed){clearAnchor();hideClock();return;}
        if(s.blocked||!s.complete||!s.lock){hideClock();return;}
        lastConfirmedAt=SystemClock.uptimeMillis();
        Rect dimensions=LockConfig.screen(this);
        if(dimensions.width()>=dimensions.height()){hideClock();resetAnchor();return;}
        if(screenBounds!=null&&!screenBounds.equals(dimensions)){hideClock();resetAnchor();}
        float rawShift=0;
        if(!s.anchor.isEmpty()){
            if(!s.anchor.equals(anchorId)){anchorId=s.anchor;anchorRestY=s.y;}
            else if(s.y>anchorRestY)anchorRestY=s.y;
            rawShift=Math.min(0,s.y-anchorRestY);
        }
        // Move only inside the safe central band. Fade to zero at its upper edge.
        Rect region=cfg.region(dimensions.width(),dimensions.height(),LockConfig.wallFile(this).exists());
        float maxUp=Math.max(0,region.top-dimensions.height()*.14f);
        float progress=rawShift<0?LockConfig.clamp(-rawShift/Math.max(1,maxUp),0,1):0;
        float target=Math.max(-maxUp,rawShift);
        float alpha=1-progress;
        if(overlay==null){
            if(alpha>.01f)showClock(dimensions,region,target,progress,alpha);
        }else{
            animateTo(target,alpha,progress,alpha<=.01f,130);
        }
    }
    private void clearAnchor(){anchorId="";anchorRestY=0;}
    private void resetAnchor(){clearAnchor();screenBounds=null;}
    private void showClock(Rect dimensions,Rect region,float shift,float progress,float alpha){
        if(!eligible()||overlay!=null)return;
        try{
            screenBounds=new Rect(dimensions);baseRegion=new Rect(region);
            offsetY=shift;swipeProgress=progress;opacity=alpha;
            Rect moved=new Rect(region);moved.offset(0,Math.round(shift));
            // Reuse the detached decorative view, including decoded wallpaper and loaded frames.
            // Its window is removed completely whenever SystemUI is not on the lockscreen.
            java.io.File wall=LockConfig.wallFile(this);
            long modified=wall.lastModified(),size=wall.length();
            if(cachedView==null||cachedScreen==null||!cachedScreen.equals(dimensions)
                    ||cachedView.getParent()!=null||modified!=cachedWallModified||size!=cachedWallSize){
                cachedView=new LockClockView(this,dimensions.width(),dimensions.height(),moved,false);
                cachedScreen=new Rect(dimensions);cachedWallModified=modified;cachedWallSize=size;
            }
            LockClockView v=cachedView;
            v.setOverlayRegion(moved,shift);v.setSwipeProgress(progress);v.setAlpha(alpha);
            WindowManager.LayoutParams lp=new WindowManager.LayoutParams(region.width(),region.height(),
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE|WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
            lp.gravity=Gravity.TOP|Gravity.LEFT;lp.x=region.left;lp.y=moved.top;
            if(Build.VERSION.SDK_INT>=30)lp.setFitInsetsTypes(0);
            lp.setTitle("AniClock — часы");
            wm.addView(v,lp);overlay=v;params=lp;
        }catch(RuntimeException ignored){hideClock();clearViewCache();}
    }
    private void clearViewCache(){cachedView=null;cachedScreen=null;cachedWallModified=-1;cachedWallSize=-1;}
    private void cancelMotion(){
        ValueAnimator old=motion;
        motion=null;
        if(old!=null)old.cancel();
    }
    private void animateTo(float targetY,float targetAlpha,float targetProgress,boolean remove,long duration){
        if(overlay==null)return;
        if(motion!=null&&Math.abs(goalY-targetY)<.5f&&Math.abs(goalOpacity-targetAlpha)<.005f
                &&Math.abs(goalProgress-targetProgress)<.005f&&goalRemove==remove)return;
        cancelMotion();
        goalY=targetY;goalOpacity=targetAlpha;goalProgress=targetProgress;goalRemove=remove;
        if(Math.abs(offsetY-targetY)<.5f&&Math.abs(opacity-targetAlpha)<.005f
                &&Math.abs(swipeProgress-targetProgress)<.005f){
            if(remove)hideClock();
            else updateFrame(targetY,targetAlpha,targetProgress);
            return;
        }
        float fromY=offsetY,fromAlpha=opacity,fromProgress=swipeProgress;
        ValueAnimator a=ValueAnimator.ofFloat(0,1);
        motion=a;a.setDuration(duration);a.setInterpolator(new DecelerateInterpolator());
        a.addUpdateListener(value->{
            if(motion!=a||overlay==null)return;
            if(!eligible()){hideClock();return;}
            float t=(Float)value.getAnimatedValue();
            updateFrame(fromY+(targetY-fromY)*t,fromAlpha+(targetAlpha-fromAlpha)*t,
                fromProgress+(targetProgress-fromProgress)*t);
        });
        a.addListener(new AnimatorListenerAdapter(){
            @Override public void onAnimationEnd(Animator animation){
                if(motion!=a)return; // A cancelled animation must not remove a revived clock.
                motion=null;
                if(remove)hideClock();
                else updateFrame(targetY,targetAlpha,targetProgress);
            }
        });
        a.start();
    }
    private void updateFrame(float y,float alpha,float progress){
        if(overlay==null)return;
        try{
            offsetY=y;opacity=alpha;swipeProgress=progress;
            Rect moved=new Rect(baseRegion);moved.offset(0,Math.round(y));
            overlay.setOverlayRegion(moved,y);
            overlay.setSwipeProgress(progress);
            overlay.setAlpha(LockConfig.clamp(alpha,0,1));
            if(params.y!=moved.top){
                params.y=moved.top;wm.updateViewLayout(overlay,params);
            }
        }catch(RuntimeException ignored){hideClock();}
    }
    private void hideClock(){
        cancelMotion();
        if(overlay!=null){
            try{wm.removeViewImmediate(overlay);}catch(RuntimeException ignored){}
            overlay=null;
        }
        params=null;offsetY=0;opacity=0;swipeProgress=0;
    }
    @Override public void onAccessibilityEvent(AccessibilityEvent event){
        if(!eligible()){hideClock();return;}
        if(event.getEventType()==AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED){
            String name=event.getClassName()==null?"":event.getClassName().toString().toLowerCase(Locale.ROOT);
            // Fast concealment for identifiable system dialogs; polling restores only on a confirmed lockscreen.
            if(name.contains("bouncer")||name.contains("password")||name.contains("keyguardpin")
                ||name.contains("pattern")||name.contains("biometric")
                ||name.contains("globalactions")||name.contains("dialog")){
                revision++;blockedUntil=SystemClock.uptimeMillis()+300;hideClock();
            }else if(name.contains("quicksettings")||name.contains("notificationshade")){
                revision++;clearAnchor();hideClock();
            }
        }
        // Re-check promptly on changes, without observing or consuming gestures.
        if(scanning)rescanRequested=true;
        h.removeCallbacks(poll);h.post(poll);
    }
    @Override public void onTrimMemory(int level){
        super.onTrimMemory(level);
        if(overlay==null&&level>=ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW)clearViewCache();
    }
    @Override public void onInterrupt(){revision++;hideClock();resetAnchor();}
    @Override public boolean onUnbind(Intent intent){cleanup();return super.onUnbind(intent);}
    @Override public void onDestroy(){cleanup();super.onDestroy();}
    private void cleanup(){
        revision++;awake=false;rescanRequested=false;h.removeCallbacks(poll);hideClock();clearViewCache();resetAnchor();
        if(registered){unregisterReceiver(screen);cfg.p.unregisterOnSharedPreferenceChangeListener(changes);registered=false;}
        if(scanner!=null){scanner.shutdownNow();scanner=null;}
    }
}
