package io.github.kinkywonder.animebase;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.io.ByteArrayOutputStream;
import java.net.*;
import java.util.Collections;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;
import org.robolectric.shadows.*;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28)
@LooperMode(LooperMode.Mode.PAUSED)
public class AniBaseUiSmoke {
    private ProxySelector systemProxy;
    @Before public void goOffline(){
        systemProxy=ProxySelector.getDefault();
        ProxySelector.setDefault(new ProxySelector(){
            public java.util.List<Proxy> select(URI u){return Collections.singletonList(new Proxy(Proxy.Type.HTTP,new InetSocketAddress("127.0.0.1",9)));}
            public void connectFailed(URI u,SocketAddress a,java.io.IOException e){}
        });
    }
    @After public void restoreNetworking(){ProxySelector.setDefault(systemProxy);}
    @Test public void actualAndroidControlsSaveThroughRecreatedDocumentPicker() throws Exception {
        ActivityController<MainActivity> controller=null;
        try{
            controller=Robolectric.buildActivity(MainActivity.class).setup();
            MainActivity a=controller.get();
            NativeLibrary.Entry lib=new NativeLibrary.Entry();
            lib.id="123";lib.key="shiki:123";lib.title="Тестовая запись";lib.list=0;lib.hidden=true;lib.poster="";a.repo.save(lib);
            click(a,"Списки");click(a,"Тестовая запись");
            assertNotNull(find(a.getWindow().getDecorView(),"Дополнительные действия"));
            click(a,"Настройки");click(a,"Списки и данные");click(a,"Экспорт списков");
            click(a,"CSV");assertTrue(((android.widget.RadioButton)find(a.getWindow().getDecorView(),"CSV")).isChecked());
            click(a,"Сохранить файл");
            final ShadowActivity.IntentForResult[] pick={null};
            waitFor(()->(pick[0]=shadowOf(a).getNextStartedActivityForResult())!=null);
            assertEquals(Intent.ACTION_CREATE_DOCUMENT,pick[0].intent.getAction());
            assertEquals("text/csv",pick[0].intent.getType());
            Bundle state=new Bundle();
            controller.pause().saveInstanceState(state).stop().destroy();controller=null;
            controller=Robolectric.buildActivity(MainActivity.class).create(state).start().resume().visible();
            MainActivity restored=controller.get();
            assertNotNull(find(restored.getWindow().getDecorView(),"Сохранить файл"));
            Uri dest=Uri.parse("content://smoke.documents/output");
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            shadowOf(restored.getContentResolver()).registerOutputStream(dest,bytes);
            restored.onActivityResult(pick[0].requestCode,Activity.RESULT_OK,new Intent().setData(dest));
            waitFor(()->bytes.size()>0);
            assertEquals("title,list\r\n\"Тестовая запись\",\"Просмотрено\"\r\n",bytes.toString("UTF-8"));
        }finally{
            if(controller!=null)controller.pause().stop().destroy();
        }
    }
    @Test public void longLibraryMountsInChunksAndOfflineDetailsPreservePersonalEdits(){
        ActivityController<MainActivity> controller=Robolectric.buildActivity(MainActivity.class).setup();
        try{
            MainActivity a=controller.get();
            for(int i=0;i<45;i++){
                NativeLibrary.Entry item=new NativeLibrary.Entry();
                item.id=Integer.toString(1000+i);item.key="shiki:"+item.id;
                item.title=String.format(java.util.Locale.ROOT,"Тайтл %03d",i);
                item.list=0;item.description="Офлайн-описание";a.repo.save(item);
            }
            // Editing a card made from a shorter catalog row must not erase details.
            NativeLibrary.Entry quick=new NativeLibrary.Entry();
            quick.id="1044";quick.key="shiki:1044";quick.list=0;quick.alias="Тайтл 044";
            a.repo.save(quick);
            click(a,"Списки");
            assertNotNull(find(a.getWindow().getDecorView(),"Тайтл 039"));
            assertNull(find(a.getWindow().getDecorView(),"Тайтл 044"));
            click(a,"Показать ещё · 40 из 45");click(a,"Тайтл 044");
            assertNotNull(find(a.getWindow().getDecorView(),"Офлайн-описание"));
            click(a,"Назад");
            assertNotNull(find(a.getWindow().getDecorView(),"Тайтл 044"));
        }finally{controller.pause().stop().destroy();}
    }
    private static void waitFor(BooleanSupplier ok)throws Exception{
        for(int n=0;n<150;n++){
            shadowOf(Looper.getMainLooper()).idleFor(24,TimeUnit.MILLISECONDS);
            if(ok.getAsBoolean())return;Thread.sleep(24);
        }
        fail("UI action timed out");
    }
    private static View find(View v,String label){
        if(label.contentEquals(v.getContentDescription()==null?"":v.getContentDescription())
            || v instanceof TextView && label.contentEquals(((TextView)v).getText()))return v;
        if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){View hit=find(g.getChildAt(i),label);if(hit!=null)return hit;}}
        return null;
    }
    private static void click(MainActivity a,String label){
        View v=find(a.getWindow().getDecorView(),label);assertNotNull(label,v);
        while(v!=null&&!v.isClickable())v=v.getParent() instanceof View?(View)v.getParent():null;
        assertNotNull(label+" click target",v);v.performClick();
    }
}
