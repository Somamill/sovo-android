package dev.sovo.player;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

public final class PortableProgressTest {
    private static final String FIXTURE = "{\"format\":\"sovo.progress\",\"version\":1,\"title\":\"Écoute · 聴く\"," +
        "\"durationMs\":30000,\"positionMs\":12500,\"bookmarks\":[{\"positionMs\":10000,\"note\":\"Café · 本\"}," +
        "{\"positionMs\":10000,\"note\":\"Café · 本\"},{\"positionMs\":28000,\"note\":\"\"}]}";

    private static PortableProgress decode(String value) throws Exception {
        return PortableProgress.read(new ByteArrayInputStream(value.getBytes(StandardCharsets.UTF_8)));
    }

    private static void check(boolean condition) {
        if (!condition) throw new AssertionError("Portable progress validation failed");
    }

    private static void reject(String value) throws Exception {
        try {
            decode(value);
            throw new AssertionError("Invalid file accepted");
        } catch (java.io.IOException | org.json.JSONException expected) { }
    }

    private static void scaleTimeline() throws Exception {
      long[] lengths=new long[100000]; java.util.Arrays.fill(lengths,10000L);
   PortableProgress.Timeline t=new PortableProgress.Timeline(lengths);
   long start=System.nanoTime(); long sum=0;
   for(int repetition=0;repetition<50000;repetition++){
      long pos = (repetition * 19999L) % t.duration();
      int track=(int)(pos/10000);
      int offset=(int)(pos%10000);
      Books.Bookmark actual=t.locate(pos,"");
      if(actual.track!=track || actual.position!=offset) throw new AssertionError(actual.track+" "+actual.position);
      sum+=actual.track;
   }
   for(long pos: new long[]{-1,0,9999,10000,t.duration()-1,t.duration(),t.duration()+1}){
      long clamped=Math.max(0,Math.min(pos,t.duration())); int track=(int)Math.min(lengths.length-1,clamped/10000);int offset=(int)(clamped-track*10000L);
      Books.Bookmark actual=t.locate(pos,"");if(actual.track!=track || actual.position!=offset) throw new AssertionError("boundary");
      if(t.offset(actual.track,actual.position)!=clamped) throw new AssertionError("round trip");
   }
    }

    public static void main(String[] args) throws Exception {
        PortableProgress data = decode(FIXTURE);
        PortableProgress.Timeline timeline = new PortableProgress.Timeline(new long[]{10_000, 3_000, 17_000});
        check(data.matches(" E\u0301coute · 聴く ", timeline.duration()));
        check(!data.matches("Other title", timeline.duration()));
        check(!data.matches(data.title, 33_001));
        Books.Bookmark position = timeline.locate(data.position, "");
        check(position.track == 1 && position.position == 2500);
        check(timeline.offset(position.track, position.position) == data.position);
        Books.Bookmark mark = timeline.locate(data.bookmarks.get(0).position, data.bookmarks.get(0).note);
        check(mark.track == 1 && mark.position == 0 && mark.note.equals("Café · 本"));
        check(timeline.locate(31_000, "").position == 17_000);
        byte[] roundTrip = data.encode();
        check(PortableProgress.read(new ByteArrayInputStream(roundTrip)).bookmarks.get(0).note.equals(mark.note));
        reject(FIXTURE.replace("\"version\":1", "\"version\":2"));
        reject(FIXTURE.replace("12500", "-1"));
        reject(FIXTURE.replace("12500", "30001"));
        reject(FIXTURE.replace("12500", "\"12500\""));
        reject(FIXTURE + " trailing");
        reject(FIXTURE + new String(new char[PortableProgress.SIZE_LIMIT]).replace('\0', ' '));
        scaleTimeline();
        System.out.println("Portable progress checks passed");
    }
}
