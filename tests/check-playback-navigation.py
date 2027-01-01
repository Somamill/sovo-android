#!/usr/bin/env python3
"""Execute actual PlaybackService navigation methods against controlled Android boundaries.

No Android emulator or audio provider is used. Only selected complete Java method
bodies from the production source are compiled with the real SkipTarget class;
the small harness models the preparing/loading/foreground/sleep boundaries.
Pass --service to reproduce against another saved revision of the source.
"""
import argparse
from pathlib import Path
import re
import shutil
import subprocess
from tempfile import TemporaryDirectory

ROOT=Path(__file__).resolve().parents[1]
SOURCE=ROOT/"src/dev/sovo/player/PlaybackService.java"
SKIP=ROOT/"src/dev/sovo/player/SkipTarget.java"

def method(source,name,optional=False):
    # Production methods open/close at the class's four-space indentation.
    # Preserve the body verbatim; only remove the Android @Override annotation
    # because the host harness does not inherit an Android Service.
    start=re.search(r"(?m)^    (?:@Override )?(?:public|private) [^\n]*\b"+name+r"\(",source)
    if not start:
        if optional:return ""
        raise ValueError("Missing service method "+name)
    end=re.search(r"(?m)^    }[ \t]*$",source[start.start():])
    if not end:raise ValueError("Missing closing brace for "+name)
    return source[start.start():start.start()+end.end()].replace("@Override ","",1)

HARNESS=r'''
package dev.sovo.player;
import java.util.*;

public final class NavigationHarness {
    static final String OPEN="open",TOGGLE="toggle",STOP="stop",SEEK="seek",SKIP="skip",
      SPEED="speed",SLEEP="sleep",OPEN_BOOKMARK="open_bookmark",RESUME_LATEST="resume_latest";
    static final int START_NOT_STICKY=2;
    static final class Intent {
        final String action;
        final Map<String,Object> data=new HashMap<>();
        Intent(String action){this.action=action;}
        Intent extra(String k,Object v){data.put(k,v);return this;}
        String getAction(){return action;}
        String getStringExtra(String k){return (String)data.get(k);}
        int getIntExtra(String k,int fallback){return (int)data.getOrDefault(k,fallback);}
        float getFloatExtra(String k,float fallback){return (float)data.getOrDefault(k,fallback);}
        boolean getBooleanExtra(String k,boolean fallback){return (boolean)data.getOrDefault(k,fallback);}
    }
    static final class Books {
        static final class Book {
            final String id;
            final List<String> tracks=List.of("first","second","third");
            Book(String id){this.id=id;}
        }
        final Map<String,Book> data=Map.of("a",new Book("a"),"b",new Book("b"));
        int savedTrack=1,savedPosition=14000,saves;
        String savedId;
        Book get(String id){return id==null?null:data.get(id);}
        String latestId="a";
        Book latestPlayed(){return get(latestId);}
        float speed(String id){return 1.25f;}
        int track(String id){return savedTrack;}
        int position(String id){return savedPosition;}
        void save(String id,int track,int position){
            savedId=id;savedTrack=track;savedPosition=position;saves++;
        }
    }
    static final class ResumeWidget {static void refresh(NavigationHarness s){s.widgetRefreshes++;}}
    int widgetRefreshes;
    static final class Player {int getDuration(){return 60000;}}
    final Books books=new Books();
    final List<String> events=new ArrayList<>();
    Books.Book book;
    Player player;
    int track,position,loads,clears,saves,jumps,plays,stops;
    long sleepDeadline;
    int sleepChapterEnd;
    boolean ready,end,wantsPlay,physicalPlaying,foreground,expired,lastAutoplay;
    float speed;
    // These deliberately model framework boundaries, not a real MediaPlayer or OS.
    void save(){saves++;events.add("save");}
    void clearSleep(){clears++;sleepChapterEnd=0;sleepDeadline=0;events.add("clearSleep");}
    void load(int at,boolean autoplay){
        loads++;player=new Player();position=at;ready=false;end=false;
        physicalPlaying=false;wantsPlay=autoplay;lastAutoplay=autoplay;
        events.add("load");
    }
    boolean playing(){return physicalPlaying;}
    int current(){return position;}
    void enterForeground(){if(!foreground){foreground=true;events.add("foreground");}}
    void play(){
        plays++;events.add("play");
        if(expired){clearSleep();pause();return;}
        wantsPlay=true;enterForeground();
    }
    void pause(){wantsPlay=false;physicalPlaying=false;foreground=false;events.add("pause");}
    void stopSelf(){stops++;events.add("stop");}
    void jump(int p){jumps++;position=p;events.add("jump");}
    void changeSpeed(float p){}
    void setSleep(int minutes,boolean fade){}
    // ACTUAL_METHODS
    void open(String id){onStartCommand(new Intent(OPEN).extra("id",id),0,1);}
    void widgetResume(){onStartCommand(new Intent(RESUME_LATEST),0,4);}
    void skipCommand(int delta){onStartCommand(new Intent(SKIP).extra("offset",delta),0,2);}
    void bookmark(int to,int at){onStartCommand(new Intent(OPEN_BOOKMARK).extra("id","a")
      .extra("track",to).extra("position",at),0,3);}
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    static NavigationHarness loaded(boolean intent,boolean physical){
        NavigationHarness s=new NavigationHarness();s.book=s.books.get("a");s.player=new Player();
        s.ready=true;s.track=0;s.position=45000;s.wantsPlay=intent;s.physicalPlaying=physical;return s;
    }
    static void duplicateOpen(){
        NavigationHarness s=new NavigationHarness();
        s.open("a");
        Player original=s.player;
        s.sleepDeadline=123456;s.sleepChapterEnd=0;
        int oldClears=s.clears,saves=s.saves;
        for(int i=0;i<20;i++)s.open("a");
        check(s.loads==1,"same-book OPEN during prepare created "+s.loads+" players (expected 1)");
        check(s.player==original&&s.position==14000&&s.track==1,"prepare identity/resume position changed");
        check(s.sleepDeadline==123456&&s.clears==oldClears&&s.saves==saves,"duplicate OPEN cleared sleep/progress");
        check(s.wantsPlay,"play intent lost");
        System.out.println("20 repeated OPEN commands: load count "+s.loads);
    }
    static void redoAfterPause(){
        NavigationHarness s=new NavigationHarness();s.open("a");Player p=s.player;
        s.onStartCommand(new Intent(TOGGLE),0,2);check(!s.wantsPlay,"toggle must cancel autoplay");
        s.open("a");check(s.loads==1&&s.player==p&&s.wantsPlay,"reopen while waiting must resume existing prepare");
    }
    static void foregroundBeforeExpiredSleep(){
        NavigationHarness s=loaded(false,false);s.expired=true;s.sleepDeadline=1;
        s.open("a");
        check(s.events.indexOf("foreground")>=0&&s.events.indexOf("foreground")<s.events.indexOf("play"),
            "foreground-service OPEN was not promoted before expired sleep paused the reused player");
        check(!s.wantsPlay&&!s.foreground,"expired sleep may not start audio");
    }
    static void retryOrNewBook(){
        NavigationHarness s=loaded(false,false);s.ready=false;s.player=null;
        s.open("a");check(s.loads==1&&s.player!=null,"failed/released player must be reloaded");
        s.open("b");check(s.loads==2&&s.book.id.equals("b"),"different book must be loaded");
        s.end=true;s.open("b");check(s.loads==3,"completed same book must reload");
    }
    static void crossingPreservesIntent(){
        NavigationHarness s=loaded(true,false);s.sleepChapterEnd=55000;
        s.skipCommand(SkipTarget.FORWARD);
        check(s.track==1&&s.position==0&&s.loads==1,"forward skip missed next file");
        check(s.lastAutoplay,"in-flight playing intent lost when isPlaying is temporarily false");
        check(s.sleepChapterEnd==0,"old file-relative chapter sleep leaked to new file");
        check(s.books.savedTrack==1&&s.books.savedPosition==0&&s.books.saves==1,"resume checkpoint wrong");
    }
    static void chapterTimerNoLeak(){
        NavigationHarness s=loaded(true,true);s.sleepChapterEnd=55000;
        s.skipCommand(SkipTarget.FORWARD);
        check(s.sleepChapterEnd==0&&s.clears==1,"manual next-file skip must clear chapter-relative timer");
    }
    static void wallTimerAndPausedStay(){
        NavigationHarness s=loaded(false,false);s.sleepDeadline=99999;
        s.skipCommand(SkipTarget.FORWARD);
        check(s.loads==1&&!s.lastAutoplay&&s.sleepDeadline==99999&&s.clears==0,
            "paused navigation must not autoplay or discard wall timer");
    }
    static void sameFileAndBookmarks(){
        NavigationHarness s=loaded(true,true);s.sleepChapterEnd=55000;
        s.position=10000;s.skipCommand(SkipTarget.FORWARD);
        check(s.jumps==1&&s.loads==0&&s.sleepChapterEnd==55000,"same-file skip changed timer/reloaded");
        s.bookmark(2,12000);
        check(s.track==2&&s.position==12000&&s.lastAutoplay&&s.sleepChapterEnd==0&&s.books.saves==1,
            "cross-file bookmark does not share navigation behavior");
        s.bookmark(-1,0);check(s.loads==1,"invalid bookmark caused load");
    }
    static void oldEndBoundary(){
        NavigationHarness s=loaded(true,true);s.track=2;s.position=59000;
        s.skipCommand(SkipTarget.FORWARD);
        check(s.track==2&&s.position==59999&&s.loads==0,"last-file skip exceeded bounds");
    }

    static void widgetActiveNoop(){
        NavigationHarness s=loaded(true,true);s.books.latestId="b";Player p=s.player;
        s.widgetResume();
        check(s.book.id.equals("a")&&s.player==p&&s.loads==0&&s.plays==0,"active widget tap switched or restarted playback");
    }
    static void widgetPausedPreparing(){
        NavigationHarness s=new NavigationHarness();s.open("a");Player p=s.player;
        s.onStartCommand(new Intent(TOGGLE),0,2);
        check(!s.wantsPlay,"pause while preparing");
        s.widgetResume();
        check(s.loads==1&&s.player==p&&s.position==14000&&s.wantsPlay,
            "widget resumed by replacing the preparing player");
    }
    static void widgetNoHistory(){
        NavigationHarness s=new NavigationHarness();s.books.latestId=null;s.widgetResume();
        check(s.widgetRefreshes==1&&s.stops==1&&s.loads==0,"missing history should refresh widget and stop");
    }
    static void widgetExpiredPaused(){
        NavigationHarness s=loaded(false,false);s.expired=true;s.sleepDeadline=1;s.widgetResume();
        check(s.events.indexOf("foreground")>=0&&s.events.indexOf("foreground")<s.events.indexOf("play"),
            "widget foreground request missed promotion");
        check(!s.wantsPlay&&!s.foreground,"expired sleep must not start audio");
    }
    public static void main(String[] args){
        List<Runnable> checks=List.of(NavigationHarness::duplicateOpen,NavigationHarness::redoAfterPause,
          NavigationHarness::foregroundBeforeExpiredSleep,NavigationHarness::retryOrNewBook,
          NavigationHarness::crossingPreservesIntent,NavigationHarness::chapterTimerNoLeak,
          NavigationHarness::wallTimerAndPausedStay,NavigationHarness::sameFileAndBookmarks,NavigationHarness::oldEndBoundary,
          NavigationHarness::widgetActiveNoop,NavigationHarness::widgetPausedPreparing,
          NavigationHarness::widgetNoHistory,NavigationHarness::widgetExpiredPaused);
        String[] names={"duplicate-open","resume-pending","foreground-expired-sleep","retry/new/end",
          "crossing-intent","chapter-timer","paused-wall-timer","same-file/bookmark","last-file","widget-active-noop","widget-paused-prepare","widget-no-history","widget-expired-sleep"};
        int passed=0;
        for(int i=0;i<checks.size();i++)try{checks.get(i).run();passed++;System.out.println("PASS "+names[i]);}
          catch(AssertionError error){System.out.println("FAIL "+names[i]+": "+error.getMessage());}
        System.out.printf("%d/%d controlled service navigation cases passed%n",passed,checks.size());
        if(passed!=checks.size())System.exit(1);
    }
}
'''

def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--service",type=Path,default=SOURCE)
    args=parser.parse_args()
    source=args.service.read_text()
    methods="\n".join(method(source,n,n=="navigateToTrack") for n in
        ("onStartCommand","skip","openBookmark","navigateToTrack"))
    java=shutil.which("java")
    if not java:raise SystemExit("Java runtime unavailable")
    javac=shutil.which("javac")
    compiler=[javac] if javac else [java,"-m","jdk.compiler/com.sun.tools.javac.Main"]
    with TemporaryDirectory(prefix="sovo-navigation-") as temp:
        directory=Path(temp)
        harness=directory/"NavigationHarness.java"
        harness.write_text(HARNESS.replace("// ACTUAL_METHODS",methods))
        subprocess.run([*compiler,"-d",str(directory),str(SKIP),str(harness)],check=True)
        subprocess.run([java,"-cp",str(directory),"dev.sovo.player.NavigationHarness"],check=True)

if __name__=="__main__":main()
