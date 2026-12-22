package com.example.wearboardgames;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.HapticFeedbackConstants;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Compact home for the remaining short-session v7 games.
 *
 * These games intentionally share one renderer because their state machines are tiny. Complex
 * real-time and board games live in dedicated Views/Engines. This removes the final runtime
 * dependency on the old 2k-line GameHubView without replacing it with another monolith.
 */
public final class ClassicMiniGameView extends BaseGameView {
    private static final int[] MODES = {
            GameModes.TICTACTOE, GameModes.SLIDE_PUZZLE, GameModes.LIGHTS_OUT,
            GameModes.MEMORY_MATCH, GameModes.NIM, GameModes.WHACK_MOLE,
            GameModes.BLACKJACK, GameModes.QUICK_DRAW
    };

    private final Random random = new Random();
    private final int[] a = new int[32];
    private final int[] b = new int[32];
    private int score, turn, selected = -1, second = -1, moves;
    private int target, target2;
    private long phaseAt, deadline;
    private boolean waiting, ready, pausedPhase;
    private final RectF scratchRect = new RectF();
    private final RectF scratchRect2 = new RectF();
    private final RectF squareRect = new RectF();
    private final RectF buttonRect = new RectF();

    public ClassicMiniGameView(Context context) { super(context); }

    public static boolean supportsMode(int mode) {
        for (int value : MODES) if (value == mode) return true;
        return false;
    }

    @Override protected boolean supportsGameMode(int candidate) { return supportsMode(candidate); }
    @Override protected int gameMode() { return activeGameMode(); }
    @Override public boolean keepsScreenOn() {
        int m = activeGameMode();
        return m == GameModes.WHACK_MOLE || m == GameModes.QUICK_DRAW;
    }
    @Override protected boolean lowerMetricIsBetter() {
        int m = activeGameMode();
        return m == GameModes.SLIDE_PUZZLE || m == GameModes.LIGHTS_OUT ||
                m == GameModes.MEMORY_MATCH || m == GameModes.QUICK_DRAW;
    }

    @Override protected void resetGame() {
        prepareForFreshRound();
        Arrays.fill(a, 0); Arrays.fill(b, 0);
        score = turn = moves = 0; selected = second = -1;
        waiting = ready = pausedPhase = false;
        phaseAt = now(); deadline = 0;
        int m = activeGameMode();
        if (m == GameModes.TICTACTOE) {
            Arrays.fill(a, 0);
        } else if (m == GameModes.SLIDE_PUZZLE) {
            for (int i=0;i<9;i++) a[i]=(i+1)%9;
            for (int i=0;i<90;i++) slideMove(random.nextInt(4), false);
            moves = 0;
        } else if (m == GameModes.LIGHTS_OUT) {
            for (int i=0;i<10;i++) toggleLight(random.nextInt(16));
            moves = 0;
        } else if (m == GameModes.MEMORY_MATCH) {
            List<Integer> cards = new ArrayList<>();
            for(int i=1;i<=8;i++){cards.add(i);cards.add(i);} Collections.shuffle(cards);
            for(int i=0;i<16;i++) a[i]=cards.get(i);
        } else if (m == GameModes.NIM) {
            target = 15; turn = 0;
        } else if (m == GameModes.WHACK_MOLE) {
            target=random.nextInt(9); phaseAt=now(); deadline=now()+30_000;
        } else if (m == GameModes.BLACKJACK) {
            a[0]=drawCard();a[1]=drawCard(); b[0]=drawCard();b[1]=drawCard();
            target=2;target2=2;
        } else if (m == GameModes.QUICK_DRAW) {
            waiting=true; ready=false; deadline=now()+1500+random.nextInt(2500);
        }
    }

    private RectF area(){return gamePanel(roundScreen ? .10f : .07f);}

    @Override protected void drawGame(Canvas c) {
        int m=activeGameMode();
        if(m==GameModes.TICTACTOE) drawTicTacToe(c);
        else if(m==GameModes.SLIDE_PUZZLE) drawGridNumbers(c,3,"数字华容道","步数 "+moves,true);
        else if(m==GameModes.LIGHTS_OUT) drawLights(c);
        else if(m==GameModes.MEMORY_MATCH) drawMemory(c);
        else if(m==GameModes.NIM) drawNim(c);
        else if(m==GameModes.WHACK_MOLE) drawWhack(c);
        else if(m==GameModes.BLACKJACK) drawBlackjack(c);
        else if(m==GameModes.QUICK_DRAW) drawQuickDraw(c);
    }

    private void drawTicTacToe(Canvas c){
        drawHeader(c,"井字棋",isSinglePlayer()?"你是 X · 对战手表":"双人同屏");
        RectF r=squareArea(.78f); panel(c,r); float cell=r.width()/3f;
        p.setStrokeWidth(dp(2));p.setColor(themeMuted());p.setStyle(Paint.Style.STROKE);
        for(int i=1;i<3;i++){c.drawLine(r.left+i*cell,r.top,r.left+i*cell,r.bottom,p);c.drawLine(r.left,r.top+i*cell,r.right,r.top+i*cell,p);}p.setStyle(Paint.Style.FILL);
        for(int i=0;i<9;i++) if(a[i]!=0) text(c,a[i]==1?"×":"○",r.left+(i%3+.5f)*cell,r.top+(i/3+.65f)*cell,cell*.55f,a[i]==1?themePrimary():themeSecondary(),true,Paint.Align.CENTER);
    }

    private void drawGridNumbers(Canvas c,int n,String title,String sub,boolean blankZero){
        drawHeader(c,title,sub);RectF r=squareArea(.78f);float gap=dp(4),cell=(r.width()-gap*(n-1))/n;
        for(int i=0;i<n*n;i++){int v=a[i];float x=r.left+(i%n)*(cell+gap),y=r.top+(i/n)*(cell+gap);scratchRect.set(x,y,x+cell,y+cell);RectF q=scratchRect;p.setColor(v==0&&blankZero?themeBg():themeSurfaceHigh());c.drawRoundRect(q,dp(9),dp(9),p);if(!(v==0&&blankZero))text(c,String.valueOf(v),q.centerX(),q.centerY()+cell*.13f,cell*.34f,themeText(),true,Paint.Align.CENTER);}
    }

    private void drawLights(Canvas c){
        drawHeader(c,"熄灯解谜","步数 "+moves+" · 全部熄灭即完成");RectF r=squareArea(.76f);float gap=dp(5),cell=(r.width()-gap*3)/4f;
        for(int i=0;i<16;i++){float x=r.left+(i%4)*(cell+gap),y=r.top+(i/4)*(cell+gap);p.setColor(a[i]==1?Color.rgb(255,211,84):themeSurfaceHigh());scratchRect.set(x,y,x+cell,y+cell);c.drawRoundRect(scratchRect,dp(10),dp(10),p);}
    }

    private void drawMemory(Canvas c){
        drawHeader(c,"记忆配对","配对 "+score+" / 8 · 翻牌 "+moves);RectF r=squareArea(.78f);float gap=dp(4),cell=(r.width()-gap*3)/4f;
        for(int i=0;i<16;i++){float x=r.left+(i%4)*(cell+gap),y=r.top+(i/4)*(cell+gap);scratchRect.set(x,y,x+cell,y+cell);RectF q=scratchRect;boolean show=b[i]==1||i==selected||i==second;p.setColor(show?themeSurfaceHigh():themeSurface());c.drawRoundRect(q,dp(8),dp(8),p);if(show)text(c,String.valueOf(a[i]),q.centerX(),q.centerY()+cell*.12f,cell*.34f,b[i]==1?GOOD:themePrimary(),true,Paint.Align.CENTER);}
    }

    private void drawNim(Canvas c){
        drawHeader(c,"Nim 取石","剩余 "+target+" · 每次取 1–3 个");RectF r=area();panel(c,r);for(int i=0;i<target;i++){float x=r.left+r.width()*(.12f+(i%5)*.19f),y=r.top+r.height()*(.18f+(i/5)*.25f);p.setColor(themePrimary());c.drawCircle(x,y,s()*.026f,p);}for(int i=0;i<3;i++){RectF q=buttonCell(r,i,3);p.setColor(themeSurfaceHigh());c.drawRoundRect(q,dp(12),dp(12),p);text(c,"取 "+(i+1),q.centerX(),q.centerY()+s()*.012f,s()*.03f,themeText(),true,Paint.Align.CENTER);}
    }

    private void drawWhack(Canvas c){
        long left=Math.max(0,deadline-now());if(left>0&&now()-phaseAt>700){target=random.nextInt(9);phaseAt=now();}
        drawHeader(c,"打地鼠",String.format(Locale.US,"%.1fs · %d 分",left/1000f,score));
        RectF r=squareArea(.76f);float gap=dp(5),cell=(r.width()-gap*2)/3f;
        for(int i=0;i<9;i++){
            float cx=r.left+(i%3)*(cell+gap)+cell/2f,cy=r.top+(i/3)*(cell+gap)+cell/2f,rad=cell*.38f;
            // Burrow hole rim + dark recess
            p.setStyle(Paint.Style.FILL);p.setColor(0xFF1A1E26);c.drawCircle(cx,cy,rad,p);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(1.2f));p.setColor(0xFF3A4252);c.drawCircle(cx,cy,rad,p);
            if(i==target){
                float pop=Math.min(1f,(now()-phaseAt)/110f);
                float mr=rad*(0.62f+0.26f*pop);
                p.setStyle(Paint.Style.FILL);
                p.setColor(0xFFD9945A);c.drawCircle(cx,cy,mr,p);
                p.setColor(0xFFF3C38F);c.drawCircle(cx,cy+mr*.16f,mr*.46f,p);
                p.setColor(0xFF1C1F26);c.drawCircle(cx-mr*.30f,cy-mr*.18f,mr*.13f,p);c.drawCircle(cx+mr*.30f,cy-mr*.18f,mr*.13f,p);
                p.setColor(0xFFFF6B7A);c.drawCircle(cx,cy+mr*.05f,mr*.14f,p);
            }
        }
        p.setStyle(Paint.Style.FILL);
        if(left<=0){finishRound(1,"时间到",score+" 分",score);return;}
        invalidateSoon(Math.max(1, Math.min(80, Math.min(deadline-now(),phaseAt+701-now()))));
    }

    private void drawBlackjack(Canvas c){
        int ps=handValue(a,target), ds=handValue(b,target2);drawHeader(c,"21 点","你 "+ps+" · 庄家 "+(pausedPhase?ds:"?"));
        RectF r=area();panel(c,r);
        text(c,"庄家",r.centerX(),r.top+r.height()*.15f,s()*.022f,themeMuted(),false,Paint.Align.CENTER);
        drawCards(c,b,pausedPhase?target2:1,r.centerX(),r.top+r.height()*.27f,!pausedPhase);
        text(c,"你的手牌 · "+ps,r.centerX(),r.top+r.height()*.47f,s()*.024f,themePrimary(),true,Paint.Align.CENTER);
        drawCards(c,a,target,r.centerX(),r.top+r.height()*.60f,false);
        if(!pausedPhase){
            scratchRect.set(r.left+dp(8),r.bottom-r.height()*.22f,r.centerX()-dp(4),r.bottom-dp(6));RectF l=scratchRect;
            scratchRect2.set(r.centerX()+dp(4),l.top,r.right-dp(8),l.bottom);RectF rr=scratchRect2;
            p.setStyle(Paint.Style.FILL);p.setColor(themePrimary());c.drawRoundRect(l,dp(12),dp(12),p);
            p.setColor(themeSurfaceHigh());c.drawRoundRect(rr,dp(12),dp(12),p);
            text(c,"要牌",l.centerX(),l.centerY()+s()*.011f,s()*.028f,themeBg(),true,Paint.Align.CENTER);
            text(c,"停牌",rr.centerX(),rr.centerY()+s()*.011f,s()*.028f,themeText(),true,Paint.Align.CENTER);
        }
    }

    private void drawQuickDraw(Canvas c){
        if(waiting&&now()>=deadline){waiting=false;ready=true;phaseAt=now();haptic(HapticFeedbackConstants.CLOCK_TICK);}
        drawHeader(c,"极速反应",ready?"现在点！":"等屏幕变绿");
        RectF r=area();
        float cx=r.centerX(),cy=r.centerY(),rad=Math.min(r.width(),r.height())*.44f;
        p.setStyle(Paint.Style.FILL);
        p.setColor(ready?Color.argb(50,104,219,159):Color.argb(36,154,203,255));
        c.drawCircle(cx,cy,rad*1.08f,p);
        p.setColor(ready?GOOD:themeSurfaceHigh());
        c.drawCircle(cx,cy,rad,p);
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(2.5f));
        p.setColor(ready?Color.WHITE:themePrimary());
        c.drawCircle(cx,cy,rad,p);
        p.setStyle(Paint.Style.FILL);
        text(c,ready?"GO!":"WAIT",cx,cy+s()*.026f,s()*.072f,ready?themeBg():themeMuted(),true,Paint.Align.CENTER);
        if(waiting)invalidateSoon(Math.max(1,deadline-now()));
    }

    private RectF squareArea(float fraction){RectF g=area();float side=Math.min(g.width(),g.height())*fraction;squareRect.set(g.centerX()-side/2,g.centerY()-side/2,g.centerX()+side/2,g.centerY()+side/2);return squareRect;}
    private RectF buttonCell(RectF r,int index,int count){float gap=dp(5),w=(r.width()-dp(16)-gap*(count-1))/count;float x=r.left+dp(8)+index*(w+gap);float top=r.bottom-r.height()*.30f;buttonRect.set(x,top,x+w,r.bottom-dp(8));return buttonRect;}
    private int indexAt(RectF r,int n,float x,float y){if(!r.contains(x,y))return-1;int col=(int)((x-r.left)/(r.width()/n)),row=(int)((y-r.top)/(r.height()/n));return Math.max(0,Math.min(n*n-1,row*n+col));}

    @Override protected void onGameTap(float x,float y){
        int m=activeGameMode();
        if(m==GameModes.TICTACTOE) tapTtt(x,y);
        else if(m==GameModes.SLIDE_PUZZLE) tapSlide(x,y);
        else if(m==GameModes.LIGHTS_OUT){int i=indexAt(squareArea(.76f),4,x,y);if(i>=0){toggleLight(i);moves++;if(allLightsOff())finishRound(1,"解开了",moves+" 步",moves);}}
        else if(m==GameModes.MEMORY_MATCH) tapMemory(x,y);
        else if(m==GameModes.NIM) tapNim(x,y);
        else if(m==GameModes.WHACK_MOLE){int i=indexAt(squareArea(.76f),3,x,y);if(i==target){score++;target=random.nextInt(9);phaseAt=now();haptic(HapticFeedbackConstants.CLOCK_TICK);}}
        else if(m==GameModes.BLACKJACK) tapBlackjack(x,y);
        else if(m==GameModes.QUICK_DRAW) tapQuickDraw();
        invalidate();
    }

    private void tapTtt(float x,float y){int i=indexAt(squareArea(.78f),3,x,y);if(i<0||a[i]!=0)return;a[i]=turn==0?1:2;if(checkLine(a[i])){finishRound(1,(a[i]==1?"X":"O")+" 获胜","完成三连",1);return;}if(boardFull()){finishRound(0,"平局","棋盘已满",0);return;}turn=1-turn;if(isSinglePlayer()&&turn==1){int move=bestTttMove();a[move]=2;if(checkLine(2)){finishRound(-1,"手表获胜","再试一次",0);return;}if(boardFull()){finishRound(0,"平局","棋盘已满",0);return;}turn=0;}}
    private boolean checkLine(int v){int[][] l={{0,1,2},{3,4,5},{6,7,8},{0,3,6},{1,4,7},{2,5,8},{0,4,8},{2,4,6}};for(int[] q:l)if(a[q[0]]==v&&a[q[1]]==v&&a[q[2]]==v)return true;return false;}
    private boolean boardFull(){for(int i=0;i<9;i++)if(a[i]==0)return false;return true;}
    private int bestTttMove(){return bestTttMove(a);}
    static int bestTttMove(int[] board){
        int bestIdx=-1,bestScore=Integer.MIN_VALUE;
        for(int i=0;i<9;i++){
            if(board[i]!=0)continue;
            board[i]=2;
            int sc=tttMinimax(board,false,0);
            board[i]=0;
            if(sc>bestScore){bestScore=sc;bestIdx=i;}
        }
        return bestIdx>=0?bestIdx:0;
    }
    private static int tttMinimax(int[] board,boolean aiTurn,int depth){
        if(hasLine(board,2))return 10-depth;
        if(hasLine(board,1))return depth-10;
        boolean full=true;for(int i=0;i<9;i++)if(board[i]==0){full=false;break;}
        if(full)return 0;
        if(aiTurn){
            int best=Integer.MIN_VALUE;
            for(int i=0;i<9;i++)if(board[i]==0){board[i]=2;best=Math.max(best,tttMinimax(board,false,depth+1));board[i]=0;}
            return best;
        }else{
            int best=Integer.MAX_VALUE;
            for(int i=0;i<9;i++)if(board[i]==0){board[i]=1;best=Math.min(best,tttMinimax(board,true,depth+1));board[i]=0;}
            return best;
        }
    }
    private static boolean hasLine(int[] b,int v){int[][] l={{0,1,2},{3,4,5},{6,7,8},{0,3,6},{1,4,7},{2,5,8},{0,4,8},{2,4,6}};for(int[] q:l)if(b[q[0]]==v&&b[q[1]]==v&&b[q[2]]==v)return true;return false;}

    private void tapSlide(float x,float y){RectF r=squareArea(.78f);int i=indexAt(r,3,x,y);if(i<0)return;int zero=-1;for(int k=0;k<9;k++)if(a[k]==0)zero=k;if(Math.abs(i/3-zero/3)+Math.abs(i%3-zero%3)==1){a[zero]=a[i];a[i]=0;moves++;if(slideSolved())finishRound(1,"拼好了",moves+" 步",moves);}}
    private void slideMove(int dir,boolean count){int z=0;for(int i=0;i<9;i++)if(a[i]==0)z=i;int row=z/3,col=z%3,n=z;if(dir==0&&row>0)n=z-3;if(dir==1&&row<2)n=z+3;if(dir==2&&col>0)n=z-1;if(dir==3&&col<2)n=z+1;if(n!=z){a[z]=a[n];a[n]=0;if(count)moves++;}}
    private boolean slideSolved(){for(int i=0;i<8;i++)if(a[i]!=i+1)return false;return a[8]==0;}

    private void toggleLight(int idx){int row=idx/4,col=idx%4;int[][] d={{0,0},{1,0},{-1,0},{0,1},{0,-1}};for(int[] q:d){int rr=row+q[0],cc=col+q[1];if(rr>=0&&rr<4&&cc>=0&&cc<4)a[rr*4+cc]^=1;}}
    private boolean allLightsOff(){for(int i=0;i<16;i++)if(a[i]!=0)return false;return true;}

    private void tapMemory(float x,float y){int i=indexAt(squareArea(.78f),4,x,y);if(i<0||b[i]==1)return;if(second>=0){selected=second=-1;}if(selected<0){selected=i;return;}if(i==selected)return;second=i;moves++;if(a[selected]==a[second]){b[selected]=b[second]=1;score++;selected=second=-1;haptic(HapticFeedbackConstants.CONFIRM);if(score==8)finishRound(1,"全部配对",moves+" 次翻牌",moves);}else{haptic(HapticFeedbackConstants.REJECT);}}

    private void tapNim(float x,float y){RectF r=area();int take=-1;for(int i=0;i<3;i++)if(buttonCell(r,i,3).contains(x,y))take=i+1;if(take<1||take>target)return;target-=take;moves++;if(target<=0){finishRound(1,turn==0?"你赢了":"玩家 2 赢了","最后一颗被取走",moves);return;}turn=1-turn;if(isSinglePlayer()&&turn==1){int ai=target%4; if(ai==0)ai=1+random.nextInt(Math.min(3,target));target-=Math.min(ai,target);moves++;if(target<=0){finishRound(-1,"手表赢了","最佳策略命中",moves);return;}turn=0;}}

    private int drawCard(){return 1+random.nextInt(13);}
    static int handValue(int[] hand,int count){int sum=0,aces=0;for(int i=0;i<count;i++){int v=hand[i];sum+=v==1?11:Math.min(v,10);if(v==1)aces++;}while(sum>21&&aces-->0)sum-=10;return sum;}
    private void drawCards(Canvas c,int[] hand,int count,float cx,float y,boolean showBackCard){
        int total=count+(showBackCard?1:0);
        float gap=s()*.074f,start=cx-(total-1)*gap/2f;
        for(int i=0;i<total;i++){
            scratchRect.set(start+i*gap-s()*.032f,y-s()*.048f,start+i*gap+s()*.032f,y+s()*.048f);
            RectF q=scratchRect;
            if(showBackCard&&i==count){
                p.setStyle(Paint.Style.FILL);p.setColor(0xFF28436E);c.drawRoundRect(q,dp(5),dp(5),p);
                p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(1f));p.setColor(themePrimary());c.drawRoundRect(q,dp(5),dp(5),p);
                p.setStyle(Paint.Style.FILL);text(c,"?",q.centerX(),q.centerY()+s()*.012f,s()*.026f,themePrimary(),true,Paint.Align.CENTER);
            }else{
                int val=hand[i];
                boolean redSuit=(val+i)%2==0;
                p.setStyle(Paint.Style.FILL);p.setColor(0xFFF6F8FC);c.drawRoundRect(q,dp(5),dp(5),p);
                p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(0.9f));p.setColor(0xFFC7D0DF);c.drawRoundRect(q,dp(5),dp(5),p);
                p.setStyle(Paint.Style.FILL);
                text(c,cardName(val),q.centerX(),q.centerY()+s()*.010f,s()*.026f,redSuit?0xFFD93848:0xFF1A202C,true,Paint.Align.CENTER);
            }
        }
    }
    static String cardName(int v){return v==1?"A":v==11?"J":v==12?"Q":v==13?"K":String.valueOf(v);}
    private void tapBlackjack(float x,float y){if(pausedPhase)return;RectF r=area();boolean hit=x<r.centerX();if(hit){if(target<a.length)a[target++]=drawCard();int ps=handValue(a,target);if(ps>21){pausedPhase=true;finishRound(-1,"爆牌",ps+" 点",ps);}}else{while(handValue(b,target2)<17&&target2<b.length)b[target2++]=drawCard();pausedPhase=true;int ps=handValue(a,target),ds=handValue(b,target2);int kind=ds>21||ps>ds?1:ps<ds?-1:0;finishRound(kind,kind>0?"你赢了":kind<0?"庄家赢了":"平局",ps+" : "+ds,ps);}}

    private void tapQuickDraw(){if(waiting&&now()>=deadline){waiting=false;ready=true;phaseAt=now();}if(waiting){finishRound(-1,"太早了","等到绿色再点",0);return;}if(ready){int reaction=(int)Math.max(1,now()-phaseAt);ready=false;finishRound(1,"反应完成",reaction+" ms",reaction);}}

    @Override protected void saveGame(){
        int m=activeGameMode();
        if(!isPersistable(m))return;
        String payload;
        if(m==GameModes.TICTACTOE)payload="ttt|"+join(a,9)+"|"+turn;
        else if(m==GameModes.SLIDE_PUZZLE)payload="slide|"+join(a,9)+"|"+moves;
        else if(m==GameModes.LIGHTS_OUT)payload="lights|"+join(a,16)+"|"+moves;
        else if(m==GameModes.MEMORY_MATCH)payload="memory|"+join(a,16)+"|"+join(b,16)+"|"+score+"|"+moves;
        else if(m==GameModes.NIM)payload="nim|"+target+"|"+turn+"|"+moves;
        else if(m==GameModes.BLACKJACK)payload="bj|"+join(a,target)+"|"+join(b,target2);
        else return;
        GameSaveManager.save(prefs,m,2,isSinglePlayer(),payload);
    }

    @Override protected boolean restoreGame(){
        GameSaveManager.SaveRecord rec=GameSaveManager.load(prefs,activeGameMode());if(rec==null||rec.payload==null)return false;
        try{String[] p=rec.payload.split("\\|",-1);int m=activeGameMode();
            if(m==GameModes.TICTACTOE&&p.length>=3&&"ttt".equals(p[0])){parseInto(p[1],a,9);turn=Integer.parseInt(p[2]);return true;}
            if(m==GameModes.SLIDE_PUZZLE&&p.length>=3&&"slide".equals(p[0])){parseInto(p[1],a,9);moves=Integer.parseInt(p[2]);return true;}
            if(m==GameModes.LIGHTS_OUT&&p.length>=3&&"lights".equals(p[0])){parseInto(p[1],a,16);moves=Integer.parseInt(p[2]);return true;}
            if(m==GameModes.MEMORY_MATCH&&p.length>=5&&"memory".equals(p[0])){parseInto(p[1],a,16);parseInto(p[2],b,16);score=Integer.parseInt(p[3]);moves=Integer.parseInt(p[4]);selected=second=-1;return true;}
            if(m==GameModes.NIM&&p.length>=4&&"nim".equals(p[0])){target=Integer.parseInt(p[1]);turn=Integer.parseInt(p[2]);moves=Integer.parseInt(p[3]);return target>0;}
            if(m==GameModes.BLACKJACK&&p.length>=3&&"bj".equals(p[0])){target=parseInto(p[1],a,a.length);target2=parseInto(p[2],b,b.length);return target>=2&&target2>=2;}
            if(LegacySaveMigrator.isLegacy(prefs)&&restoreLegacy(rec.payload)){saveGame();return true;}
        }catch(RuntimeException ignored){} return false;
    }

    private boolean restoreLegacy(String data){
        int m=activeGameMode();
        try{
            if(m==GameModes.TICTACTOE){parseInto(data,a,9);turn=prefs.getInt("save_turn",1)==2?1:0;return true;}
            if(m==GameModes.SLIDE_PUZZLE){parseInto(data,a,9);moves=prefs.getInt("save_aux",0);return true;}
            if(m==GameModes.LIGHTS_OUT){if(data.length()!=16)return false;for(int i=0;i<16;i++)a[i]=data.charAt(i)=='1'?1:0;moves=prefs.getInt("save_aux",0);return true;}
            if(m==GameModes.MEMORY_MATCH){String[] q=data.split("\\|",-1);if(q.length!=2)return false;parseInto(q[0],a,16);if(q[1].length()!=16)return false;score=0;for(int i=0;i<16;i++){b[i]=q[1].charAt(i)=='1'?1:0;if(b[i]==1)score++;}score/=2;moves=prefs.getInt("save_aux",0);selected=second=-1;return true;}
            if(m==GameModes.NIM){target=prefs.getInt("save_aux",15);turn=prefs.getInt("save_turn",1)==2?1:0;moves=0;return target>0&&target<=21;}
            if(m==GameModes.BLACKJACK){String[] q=data.split(",");if(q.length!=5&&q.length!=7)return false;int ps=Integer.parseInt(q[0]),ds=Integer.parseInt(q[1]),pc=Integer.parseInt(q[2]),dc=Integer.parseInt(q[3]);int pa=q.length==7?Integer.parseInt(q[5]):0,da=q.length==7?Integer.parseInt(q[6]):0;target=fillLegacyHand(a,ps,pc,pa);target2=fillLegacyHand(b,ds,dc,da);return target>=2&&target2>=2;}
        }catch(RuntimeException ignored){}
        return false;
    }

    private int fillLegacyHand(int[] out,int total,int count,int softAces){
        Arrays.fill(out,0);if(count<=0||count>out.length||total<count||total>21)return 0;
        int pos=0,remain=total;
        for(int i=0;i<softAces&&pos<count;i++){out[pos++]=1;remain-=11;}
        int left=count-pos;
        for(int i=0;i<left;i++){int slots=left-i-1;int value=Math.min(10,remain-slots);if(value<1)return 0;out[pos++]=value;remain-=value;}
        return remain==0?count:0;
    }

        private boolean isPersistable(int m){return m==GameModes.TICTACTOE||m==GameModes.SLIDE_PUZZLE||m==GameModes.LIGHTS_OUT||m==GameModes.MEMORY_MATCH||m==GameModes.NIM||m==GameModes.BLACKJACK;}
    private String join(int[] values,int count){StringBuilder sb=new StringBuilder();for(int i=0;i<count;i++){if(i>0)sb.append(',');sb.append(values[i]);}return sb.toString();}
    private int parseInto(String value,int[] out,int max){if(value.isEmpty())return 0;String[] q=value.split(",");int n=Math.min(Math.min(q.length,max),out.length);for(int i=0;i<n;i++)out[i]=Integer.parseInt(q[i]);return n;}
}
