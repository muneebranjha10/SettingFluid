package com.s23hype.settingfluid;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.database.ContentObserver;
import android.database.Cursor;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.AbsListView;
import android.widget.ScrollView;
import java.util.*;
import de.robv.android.xposed.*;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public class Hook implements IXposedHookLoadPackage {
    static final Uri URI=Uri.parse("content://com.s23hype.settingfluid.config");
    static final Map<View,Root> roots=new WeakHashMap<>();
    static final Map<View,Scroll> scrolls=new WeakHashMap<>();
    static final Map<View,Row> rows=new WeakHashMap<>();
    static int mode=0;
    static float strength=.8f,speed=1f;
    static boolean observing=false, loggedConfig=false;
    static boolean rvDraw=false, nestedDraw=false;
    static final Set<String> loggedViews=new HashSet<>();
    static final Handler main=new Handler(Looper.getMainLooper());
    static float clamp(float x,float lo,float hi){return Math.max(lo,Math.min(hi,x));}

    @Override public void handleLoadPackage(XC_LoadPackage.LoadPackageParam p) {
        if(!"com.android.settings".equals(p.packageName))return;
        XposedBridge.log("SettingFluid 0.4 loaded in "+p.processName);
        Class<?> rv=XposedHelpers.findClassIfExists("androidx.recyclerview.widget.RecyclerView",p.classLoader);
        if(rv!=null)try {
            XposedHelpers.findAndHookMethod(rv,"dispatchOnScrolled",int.class,int.class,new XC_MethodHook(){
                @Override protected void afterHookedMethod(MethodHookParam m){
                    View v=(View)m.thisObject;
                    try {
                        if(!observing)init(v.getContext().getApplicationContext());
                        if(mode==0||strength==0)return;
                        scroll(v).record(-(Integer)m.args[1]);
                        v.postInvalidateOnAnimation();
                    }catch(Throwable t){XposedBridge.log("SettingFluid scroll: "+t);}
                }
            });
            XposedBridge.log("SettingFluid: RecyclerView scroll callback installed");
        }catch(Throwable t){XposedBridge.log("SettingFluid: RecyclerView fallback "+t);}
        if(rv!=null)rvDraw=installDraw(rv,true);
        Class<?> ns=XposedHelpers.findClassIfExists("androidx.core.widget.NestedScrollView",p.classLoader);
        if(ns!=null){
            nestedDraw=installDraw(ns,false);
            try {
                XposedHelpers.findAndHookMethod(ns,"onScrollChanged",int.class,int.class,int.class,int.class,new XC_MethodHook(){
                    @Override protected void afterHookedMethod(MethodHookParam m){
                        try{
                            View v=(View)m.thisObject;
                            if(!observing)init(v.getContext().getApplicationContext());
                            if(mode!=0&&strength!=0)v.postInvalidateOnAnimation();
                        }catch(Throwable t){XposedBridge.log("SettingFluid nested: "+t);}
                    }
                });
            }catch(Throwable t){XposedBridge.log("SettingFluid nested fallback: "+t);}
        }
        XposedHelpers.findAndHookMethod(Activity.class,"onResume",new XC_MethodHook(){
            @Override protected void afterHookedMethod(MethodHookParam m){
                try {
                    Activity a=(Activity)m.thisObject;
                    if(!isSettings(a))return;
                    init(a.getApplicationContext());
                    attach(a.getWindow().getDecorView());
                }catch(Throwable t){XposedBridge.log(t);}
            }
        });
        XposedHelpers.findAndHookMethod(Dialog.class,"show",new XC_MethodHook(){
            @Override protected void afterHookedMethod(MethodHookParam m){
                try{
                    Dialog d=(Dialog)m.thisObject;
                    if(isSettings(d.getContext()) && d.getWindow()!=null)attach(d.getWindow().getDecorView());
                }catch(Throwable t){XposedBridge.log(t);}
            }
        });
    }
    static boolean installDraw(Class<?> cls,boolean list){
        try {
            XposedHelpers.findAndHookMethod(cls,"dispatchDraw",android.graphics.Canvas.class,new XC_MethodHook(){
                @Override protected void beforeHookedMethod(MethodHookParam m){
                    try{
                        ViewGroup host=(ViewGroup)m.thisObject;
                        if(!observing)init(host.getContext().getApplicationContext());
                        if(mode==0||strength==0)return;
                        ViewGroup content=host;
                        if(!list){
                            if(host.getChildCount()==0||!(host.getChildAt(0) instanceof ViewGroup))return;
                            content=(ViewGroup)host.getChildAt(0);
                        }
                        Scroll state=scroll(host);
                        long now=System.nanoTime();
                        double dt=state.frame==0?1./60:Math.max(.002,Math.min(.05,(now-state.frame)*1e-9));
                        state.frame=now;
                        if(render(host,content,list,dt)){
                            host.postInvalidateOnAnimation();
                            if(content!=host)content.postInvalidateOnAnimation();
                        }
                    }catch(Throwable t){XposedBridge.log("SettingFluid draw: "+t);}
                }
            });
            XposedBridge.log("SettingFluid draw hook: "+cls.getName());
            return true;
        }catch(Throwable t){XposedBridge.log("SettingFluid draw fallback: "+t);return false;}
    }
    static boolean isSettings(Context c){return c!=null&&"com.android.settings".equals(c.getPackageName());}
    static void init(Context c){
        refresh(c);
        if(observing)return;
        c.getContentResolver().registerContentObserver(URI,false,new ContentObserver(main){
            @Override public void onChange(boolean self){refresh(c);}
        });
        observing=true;
    }
    static void refresh(Context c){
        try(Cursor q=c.getContentResolver().query(URI,null,null,null,null)){
            if(q!=null&&q.moveToFirst()){
                int next=Math.max(0,Math.min(6,q.getInt(0)));
                if(next!=mode){for(View v:new ArrayList<>(rows.keySet()))restore(v);scrolls.clear();}
                mode=next;strength=clamp(q.getInt(1)/100f,0,1);
                speed=q.getColumnCount()>2?clamp(q.getInt(2)/100f,.5f,1.5f):1;
                if(mode==0||strength==0){for(View v:new ArrayList<>(rows.keySet()))restore(v);scrolls.clear();}
                for(View v:new ArrayList<>(roots.keySet()))if(v!=null)v.postInvalidateOnAnimation();
                for(View v:new ArrayList<>(scrolls.keySet()))if(v!=null)v.postInvalidateOnAnimation();
                XposedBridge.log("SettingFluid: configuration received, mode="+mode+" strength="+strength+" speed="+speed);
            }
        }catch(Throwable t){XposedBridge.log("SettingFluid config: "+t);}
    }
    static void attach(View v){
        if(roots.containsKey(v))return;
        Root r=new Root();roots.put(v,r);
        v.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener(){
            @Override public boolean onPreDraw(){
                try {
                    if(mode==0||strength==0)return true;
                    long now=System.nanoTime();
                    double dt=r.last==0?1./60:Math.max(.001,Math.min(.05,(now-r.last)*1e-9));
                    r.last=now;
                    if(walk(v,dt))v.postInvalidateOnAnimation();
                }catch(Throwable t){if(!r.error){r.error=true;XposedBridge.log(t);}}
                return true;
            }
        });
    }
    static final class Root {long last;boolean error;}
    static final class Scroll {
        float pending,velocity;boolean callback,seen;int y;long frame;
        WeakHashMap<View,Integer> tops=new WeakHashMap<>();
        void record(int dy){if(dy!=0){pending+=dy;callback=true;}}
    }
    static Scroll scroll(View v){Scroll s=scrolls.get(v);if(s==null){s=new Scroll();scrolls.put(v,s);}return s;}
    static boolean recycler(View v){
        for(Class<?> c=v.getClass();c!=null;c=c.getSuperclass())if(c.getName().endsWith(".RecyclerView")||c.getName().endsWith(".SeslRecyclerView"))return true;
        return false;
    }
    static boolean nested(View v){
        for(Class<?> c=v.getClass();c!=null;c=c.getSuperclass())if(c.getName().endsWith(".NestedScrollView"))return true;
        return false;
    }
    static boolean walk(View v,double dt){
        if(!(v instanceof ViewGroup)||!v.isShown())return false;
        ViewGroup g=(ViewGroup)v;
        boolean list=v instanceof AbsListView||recycler(v);
        boolean sv=v instanceof ScrollView||nested(v);
        if(list)return rvDraw&&recycler(v)?false:render(g,g,true,dt);
        if(sv && g.getChildCount()>0 && g.getChildAt(0) instanceof ViewGroup){if(nestedDraw&&nested(v))return false;return render(g,(ViewGroup)g.getChildAt(0),false,dt);}
        boolean active=false;
        for(int i=0;i<g.getChildCount();i++)active|=walk(g.getChildAt(i),dt);
        return active;
    }
    static boolean render(ViewGroup host,ViewGroup content,boolean list,double dt){
        Scroll s=scroll(host);
        float density=host.getResources().getDisplayMetrics().density;
        float delta=0;
        if(list){
            if(s.pending!=0){delta=s.pending;s.pending=0;}
            else {
                ArrayList<Integer> shifts=new ArrayList<>();
                for(int i=0;i<content.getChildCount();i++){
                    View v=content.getChildAt(i);Integer old=s.tops.get(v);
                    if(old!=null){int d=v.getTop()-old;if(Math.abs(d)<host.getHeight()*.65f)shifts.add(d);}
                }
                if(!shifts.isEmpty()){Collections.sort(shifts);delta=shifts.get(shifts.size()/2);}
            }
            s.tops.clear();
            for(int i=0;i<content.getChildCount();i++){View v=content.getChildAt(i);s.tops.put(v,v.getTop());}
        }else{
            int y=host.getScrollY();if(s.seen)delta=s.y-y;s.y=y;
        }
        s.seen=true;
        float raw=clamp((float)(delta/density/dt),-4200,4200);
        s.velocity+=(raw-s.velocity)*(1-(float)Math.exp(-dt/.035));
        if(Math.abs(s.velocity)<4)s.velocity=0;
        float flow=clamp(s.velocity/750f,-1,1),energy=Math.abs(flow);
        if(energy>.08f&&loggedViews.add(host.getClass().getName()))XposedBridge.log("SettingFluid active: "+host.getClass().getName()+" mode="+mode+" velocity="+s.velocity);
        boolean active=s.velocity!=0;
        float height=Math.max(1,host.getHeight());
        for(int i=0;i<content.getChildCount();i++){
            View child=content.getChildAt(i);
            if(child.getVisibility()!=View.VISIBLE||child.getHeight()==0)continue;
            float top=child.getTop()+(list?0:content.getTop()-host.getScrollY());
            if(top+child.getHeight()<-height*.25f||top>height*1.25f){restore(child);continue;}
            float pos=clamp((top+child.getHeight()/2f)/height,0,1);
            float trail=flow<0?pos:1-pos;
            float edge=Math.abs(pos*2-1);
            float offset=0, sx=0,sy=0,tilt=0,fade=0;
            double hz=4.5,damp=.75;
            switch(mode){
                case 1: // cascading, lower rows follow more slowly
                    offset=-flow*(8+34*trail);hz=5.8-2.8*trail;damp=.78;break;
                case 2: // fluid deformation along the axis
                    offset=-flow*(10+14*edge);sx=-energy*.10f;sy=energy*.12f;hz=4.3;damp=.85;break;
                case 3: // visible card tilt, depth near edges
                    offset=-flow*12;tilt=flow*(16+18*edge);sx=-energy*(.06f+.10f*edge);sy=sx;hz=4;damp=.82;break;
                case 4: // elastic oscillation on release
                    offset=-flow*32;sy=energy*.12f;sx=-energy*.045f;hz=3.4;damp=.48;break;
                case 5: // cinematic slow settling
                    offset=-flow*(9+12*edge);sx=-energy*(.04f+.12f*edge);sy=sx;fade=energy*(.10f+.38f*edge);hz=3.2;damp=.92;break;
                case 6: // fading at the leading and trailing edges
                    fade=energy*(.08f+.67f*edge*edge);sx=-energy*.07f*edge;sy=sx;hz=5;damp=.85;break;
            }
            Row row=rows.get(child);
            if(row==null){if(energy==0)continue;row=new Row(child);rows.put(child,row);child.addOnAttachStateChangeListener(detach);}
            float limit=Math.min(42,child.getHeight()/density*.42f);
            float a=clamp(offset*strength,-limit,limit);
            active|=row.step(child,dt,hz*speed,damp,density,a,sx*strength,sy*strength,tilt*strength,fade*strength);
            if(energy==0&&!row.active)restore(child);
        }
        return active;
    }
    static final View.OnAttachStateChangeListener detach=new View.OnAttachStateChangeListener(){
        public void onViewAttachedToWindow(View v){}
        public void onViewDetachedFromWindow(View v){restore(v);}
    };
    static void restore(View v){
        if(v==null)return;
        Row r=rows.remove(v);
        if(r!=null){
            v.setTranslationY(r.ty);v.setScaleX(r.sx);v.setScaleY(r.sy);v.setRotationX(r.rx);v.setAlpha(r.alpha);
            v.removeOnAttachStateChangeListener(detach);
        }
    }
    static final class Row {
        final float ty,sx,sy,rx,alpha;
        final Spring t=new Spring(),x=new Spring(),y=new Spring(),rot=new Spring(),fade=new Spring();
        boolean active;
        Row(View v){ty=v.getTranslationY();sx=v.getScaleX();sy=v.getScaleY();rx=v.getRotationX();alpha=v.getAlpha();}
        boolean step(View v,double dt,double hz,double d,float density,float a,float b,float c,float e,float f){
            t.advance(a,dt,hz,d);x.advance(b,dt,hz,d);y.advance(c,dt,hz,d);rot.advance(e,dt,hz,d);fade.advance(f,dt,hz,d);
            v.setTranslationY(ty+(float)t.x*density);
            v.setScaleX(sx*clamp(1+(float)x.x,.75f,1.22f));
            v.setScaleY(sy*clamp(1+(float)y.x,.75f,1.22f));
            v.setRotationX(rx+clamp((float)rot.x,-40,40));
            v.setAlpha(alpha*clamp(1-(float)fade.x,.22f,1));
            active=Math.abs(t.x)>.05||Math.abs(t.v)>.1||x.moving(0)||y.moving(0)||rot.moving(0)||fade.moving(0);
            return active;
        }
    }
}
