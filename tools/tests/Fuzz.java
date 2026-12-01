package vn.vietflipkey;
import java.util.*;
public class Fuzz {
  public static void main(String[] a){
    Random r=new Random(42); String keys="aeiouydwsfrxjzqtnghckmlbvp AEIODW.,!?0123456789⌫⌫⌫";
    String[] texts={"😀","❤️","🇻🇳","👨‍👩‍👧","(^_^)","bạn khỏe không"};
    int runs=0, mismatch=0; long seq=0, clock=0;
    for(int it=0; it<20000; it++){
      for(int m=0;m<2;m++){
      Composer c1=new Composer(), c2=new Composer(); c1.method=c2.method=m;
      ComposerTest.FakeField f1=new ComposerTest.FakeField(), f2=new ComposerTest.FakeField();
      int n=1+r.nextInt(40); List<Composer.Event> all=new ArrayList<>();
      for(int i=0;i<n;i++){ clock+=10+r.nextInt(600); int k=r.nextInt(keys.length()+8);
        Composer.Event e;
        if(k<keys.length()){ char ch=keys.charAt(k); e= ch=='⌫'?Composer.Event.backspace(++seq):Composer.Event.ch(ch,clock,++seq);}
        else if(k<keys.length()+6) e=Composer.Event.text(texts[r.nextInt(texts.length)], r.nextBoolean(), ++seq);
        else e=Composer.Event.reset(++seq);
        all.add(e);}
      // một bên: từng phím; bên kia: gộp ngẫu nhiên. Kết quả phải giống nhau.
      for(Composer.Event e: all) c1.apply(f1, Collections.singletonList(e));
      int i=0; while(i<all.size()){ int j=Math.min(all.size(), i+1+r.nextInt(6)); c2.apply(f2, new ArrayList<>(all.subList(i,j))); i=j; }
      runs++;
      if(!f1.text.equals(f2.text)){ mismatch++; if(mismatch<4) System.out.println("khác: ["+f1.text+"] vs ["+f2.text+"]"); }
      // thao tác ngoài: app xoá ô, đổi con trỏ ngẫu nhiên, rồi gõ tiếp — không được ném lỗi
      f1.appSets(r.nextBoolean()?"":f1.text.substring(0, r.nextInt(f1.text.length()+1)));
      if(f1.text.length()>0 && r.nextBoolean()) f1.cursorAt(r.nextInt(f1.text.length()+1));
      if(f1.text.length()>1 && r.nextInt(4)==0){int x=r.nextInt(f1.text.length()), y=r.nextInt(f1.text.length()); f1.select(Math.min(x,y),Math.max(x,y));}
      for(int q=0;q<10;q++){ clock+=100; char ch=keys.charAt(r.nextInt(keys.length())); c1.apply(f1, Collections.singletonList(ch=='⌫'?Composer.Event.backspace(++seq):Composer.Event.ch(ch,clock,++seq))); }
      }
    }
    System.out.println(runs+" lượt thử, không lỗi; khác nhau giữa gõ từng phím và gõ gộp: "+mismatch);
  }
}
