package io.github.kinkywonder.animebase;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class AniBaseReliabilityTest {
    private static void check(boolean yes,String what){if(!yes)throw new AssertionError(what);}
    private static void exports(File root)throws Exception{
        PendingExport before=new PendingExport(root);
        byte[] expected="title,list\r\nТест,Просмотрено\r\n".getBytes(StandardCharsets.UTF_8);
        String id=before.prepare(expected);
        String second=before.prepare("json\n".getBytes(StandardCharsets.UTF_8));
        // Recreate with only saved-state handle; no Activity or earlier byte array is needed.
        PendingExport restored=new PendingExport(root);
        check(restored.exists(id)&&!id.equals(second),"independent chooser requests");
        File draft=new File(new File(root,"pending-exports-v1"),id);
        check(draft.setLastModified(1),"age active fixture");
        File orphan=new File(draft.getParentFile(),second);
        check(orphan.setLastModified(1),"age orphan fixture");
        restored.prune(id);
        check(restored.exists(id)&&!restored.exists(second),"cleanup does not remove active selection");
        ByteArrayOutputStream output=new ByteArrayOutputStream();
        restored.copyTo(id,output);
        check(Arrays.equals(expected,output.toByteArray()),"exact bytes after picker/process recreation");
        boolean failed=false;
        try{restored.copyTo(id,new java.io.OutputStream(){@Override public void write(int b)throws IOException{throw new IOException("full");}});}
        catch(IOException e){failed=true;}
        check(failed,"propagate document provider write errors");
        check(!restored.exists("../outside")&&!restored.exists(null),"reject invalid handles");
        restored.discard(id);
        check(!restored.exists(id),"draft removed after completed or cancelled picker");
        failed=false;
        try{restored.copyTo(id,output);}catch(IOException e){failed=true;}
        check(failed,"missing bytes must not count as a successful save");
    }
    private static void paging(){
        List<Integer> asked=new ArrayList<>();
        CatalogPager.Result<String> filtered=CatalogPager.load(0,30,p->{
            asked.add(p);return new CatalogPager.Batch<>(p==2?Collections.singletonList("match"):Collections.emptyList(),30);
        });
        check(asked.equals(Arrays.asList(1,2))&&filtered.lastPage==2&&filtered.visible.equals(Collections.singletonList("match")),
            "filtered first page advances to the real match");
        CatalogPager.Result<String> fail=CatalogPager.load(filtered.lastPage,30,p->{throw new IOException("offline");});
        check(fail.failed&&fail.hasMore&&fail.lastPage==2,"failed append preserves previous cursor");
        CatalogPager.Result<String> retry=CatalogPager.load(fail.lastPage,30,p->{
            check(p==3,"retry resumes failed page, not page one");return new CatalogPager.Batch<>(Collections.singletonList("next"),5);});
        check(!retry.failed&&!retry.hasMore&&retry.lastPage==3,"short last page");
        CatalogPager.Result<String> none=CatalogPager.load(0,30,p->new CatalogPager.Batch<>(Collections.emptyList(),30));
        check(none.lastPage==3&&none.hasMore,"narrow filters bounded per action; not a final empty state");
        CatalogPager.Result<String> midFailure=CatalogPager.load(3,30,p->{
            if(p==5)throw new IOException("offline");
            return new CatalogPager.Batch<>(Collections.emptyList(),30);
        });
        check(midFailure.lastPage==4&&midFailure.failed&&midFailure.hasMore,"partial progress kept on failure");
        CatalogPager.Result<String> cap=CatalogPager.load(249,30,p->new CatalogPager.Batch<>(Collections.emptyList(),30));
        check(cap.lastPage==250&&!cap.hasMore,"obey provider page limit");
    }
    private static void posters(){
        int viewport=620,rowHeight=120,margin=150,checked=0;
        for(int i=0;i<2500;i++)if(PosterWindow.contains(i*rowHeight,rowHeight,viewport,margin))checked++;
        check(checked==7,"only nearby covers enter the load window in a 2500-title library");
        check(!PosterWindow.contains(-1000,120,viewport,margin)&&PosterWindow.contains(-180,120,viewport,margin),
            "old rows leave the window; near rows are prefetched");
        check(!PosterWindow.contains(0,100,0,50),"no loads before measurement");
    }
    public static void main(String[] args)throws Exception{
        exports(Files.createDirectories(new File(args[0],"synthetic-private").toPath()).toFile());
        paging();posters();System.out.println("AniBase export recovery, catalog pagination and poster viewport tests passed.");
    }
}
