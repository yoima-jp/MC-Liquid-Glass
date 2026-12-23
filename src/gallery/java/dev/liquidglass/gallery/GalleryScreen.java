package dev.liquidglass.gallery;

import dev.liquidglass.api.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;

public final class GalleryScreen extends Screen implements Glass.LightBackground, Glass.Styled {
    private final Screen parent;
    private final GlassToast toast = new GlassToast();
    private final GlassCounter counter = new GlassCounter();
    private final List<Cell> cells = new ArrayList<>();
    private int count, scroll, maxScroll, columns, cellWidth;
    private long resetAt;
    private SlideToConfirm confirm;
    private GlassActionButton action;
    private boolean failAction, grid, map;
    private GlassStyle style=Glass.defaultStyle();
    private GlassInput input;
    private GlassTabBar tabBar;

    @Override public GlassStyle glassStyle() { return style; }

    private void styleInput() {
        boolean dark=style.mode()==GlassStyle.Mode.DARK;
        input.setHint(Component.literal("入力…").withStyle(Style.EMPTY.withColor(dark?0xbbbbbb:0x666666)));
    }

    @Override public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        if (event.key()==com.mojang.blaze3d.platform.InputConstants.KEY_F7) {
            if (!event.repeat()) {
                style=switch(style.mode()) {
                    case CLEAR -> GlassStyle.LIGHT;
                    case LIGHT -> GlassStyle.DARK;
                    case DARK -> GlassStyle.CLEAR;
                };
                styleInput();
            }
            return true;
        }
        if (event.key()==com.mojang.blaze3d.platform.InputConstants.KEY_F6) {
            if (!event.repeat()) {
                map=event.hasShiftDown() && !map;
                grid=!event.hasShiftDown() && !grid;
            }
            return true;
        }
        return super.keyPressed(event);
    }

    @Override public java.util.Optional<net.minecraft.client.gui.components.events.GuiEventListener> getChildAt(double x,double y) {
        // The bottom tab bar floats above scrolled cells; hit-test it before underlying widgets.
        if (tabBar!=null && tabBar.isVisible() && tabBar.isMouseOver(x,y)) return java.util.Optional.of(tabBar);
        return super.getChildAt(x,y);
    }

    @Override public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event,boolean twice) {
        failAction = event.hasShiftDown();
        return super.mouseClicked(event,twice);
    }

    private CompletableFuture<Void> executeAction() {
        boolean fail = failAction;
        failAction = false;
        return CompletableFuture.runAsync(()->{
            if (fail) throw new IllegalStateException("Test failure");
        },CompletableFuture.delayedExecutor(900,TimeUnit.MILLISECONDS));
    }
    private record Cell(String label, AbstractWidget widget, int left, int top) {}

    public GalleryScreen(Screen parent) {
        super(Component.literal("Liquid Glass"));
        this.parent = parent;
    }

    private static Component text(String s) { return Component.literal(s); }
    private void tell(String s) { toast.show(text(s)); }

    private void cell(String name,AbstractWidget widget) {
        int n = cells.size();
        int left = (width-columns*(cellWidth+12)+12)/2 + n%columns*(cellWidth+12);
        int top = 52 + n/columns*46;
        cells.add(new Cell(name,addRenderableWidget(widget),left,top));
    }

    private GlassButton button(String label,Runnable run) {
        return new GlassButton(0,0,cellWidth,20,text(label),run);
    }

    private void popup(String name,String label,GlassPopup.Kind kind,String... options) {
        cell(name,GlassPopup.trigger(0,0,cellWidth,text(label),kind,List.of(options),
            i->{}));
    }

    @Override protected void init() {
        cells.clear();
        columns = Math.clamp((width-16)/148,1,4);
        int w = cellWidth = Math.min(154,(width-16)/columns-12);
        cell("Button",button("押す",()->{}));
        action = new GlassActionButton(0,0,w,text("実行"),text("実行中"),text("完了"),text("再試行"),1800,this::executeAction);
        cell("Action button",action);
        cell("Button group",new GlassButtonGroup(0,0,w,List.of("−","0","+"),i->count=i==1?0:count+i-1));
        cell("Tabs",new GlassTabs(0,0,w,List.of("朝","昼","夜"),0,i->{}));
        cell("Range slider",new RangeSlider(0,0,w,text("音量"),0.5,v->count=(int)Math.round(v*100)));
        cell("Switch",new GlassToggle(0,0,w,text("通知"),GlassToggle.Style.SWITCH,true,b->{}));
        cell("Checkbox",new GlassToggle(0,0,w,text("選択"),GlassToggle.Style.CHECKBOX,false,b->{}));
        confirm = new SlideToConfirm(0,0,w,text("スライドで確定"),text("確定"),()->{
            resetAt=System.nanoTime()+1800000000L;
        });
        cell("Slide to confirm",confirm);
        input=new GlassInput(0,0,w,text("入力…"),s->{});
        styleInput();
        input.setTextShadow(false);
        cell("Input",input);
        cell("Search",GlassPopup.search(0,0,w,text("検索…"),"アイテム",
            List.of("Amethyst","Apple","Bamboo","Birch","Copper","Diamond","Emerald","Gold","Iron"),i->{}));
        popup("Select","色を選択",GlassPopup.Kind.SELECT,"Cyan","Amber","Violet");
        cell("Date reel",new GlassDateReel(0,0,Math.min(100,w),LocalDateTime.now(),d->{}));
        popup("Menu","メニュー",GlassPopup.Kind.MENU,"開く","複製","共有");
        popup("Dropdown menu","並べ替え ▾",GlassPopup.Kind.DROPDOWN,"名前順","更新順","サイズ順");
        popup("Popover","詳細",GlassPopup.Kind.POPOVER,"Light","Clear");
        popup("Dialog","ダイアログ",GlassPopup.Kind.DIALOG,"キャンセル","OK");
        cell("Carousel",new GlassCarousel(0,0,w,List.of("Forest","Ocean","Desert","Snow"),i->{}));
        popup("Accordion","バイオーム",GlassPopup.Kind.ACCORDION,"Forest\n森","Ocean\n海","Snow\n雪原");
        cell("Badge",new GlassBadge(0,0,w,text("LIQUID  •  GLASS  •")));
        cell("Counter",new GlassButton(0,0,w,20,text("カウント"),()->count++) {
            @Override protected void contents(GuiGraphicsExtractor g) { counter.draw(g,getX()+getWidth()/2,getY()+6,count); }
        });
        cell("Card",new GlassCard(0,0,w,20,text("カード"),(g,x,y,a,b)->{
            var f = Glass.font();
            g.text(f,"◆",x+a/2-27,y+6,Glass.ink(),false);
            g.text(f,"Crystal",x+a/2+5-f.width("Crystal")/2,y+6,Glass.ink(),false);
        },()->{}));
        cell("Lens",new GlassTabs(0,0,w,List.of("I","II","III","IV"),1,i->{}));
        cell("Toast",button("通知を表示",()->tell("Liquid Glass")));
        cell("Cohesion",new GlassCard(0,0,w,20,text("融合"),new GlassCard.Content() {
            private final GlassLens move = new GlassLens();
            public void draw(GuiGraphicsExtractor g,int x,int y,int width,int height) {
                var f = Glass.font();
                int gap = (int)Math.round(move.follow(g.mouseX()>=x && g.mouseX()<x+width && g.mouseY()>=y && g.mouseY()<y+20 ? -6 : 1));
                int half = (width-6)/2;
                Glass.button(g,x+3,y,half,20);
                Glass.button(g,x+3+half+gap,y,half,20);
                g.text(f,"A",x+3+half/2-f.width("A")/2,y+6,Glass.ink(),false);
                g.text(f,"B",x+3+half+gap+half/2-f.width("B")/2,y+6,Glass.ink(),false);
            }
        },()->{}) {
            @Override protected void background(GuiGraphicsExtractor gui) {}
        });
        cell("Swap",new GlassButton(0,0,w,20,text("再生"),()->{}) {
            private boolean playing;
            @Override protected void activate() {
                playing = !playing;
                setMessage(text(playing?"一時停止":"再生"));
            }
        });
        cell("Reveal",new GlassReveal(0,0,w,"★",text("お気に入り"),()->{}));
        cell("Layer",new GlassCard(0,0,w,20,text("レイヤー"),
            (g,x,y,a,b)->{ var f = Glass.font(); g.text(f,"◇   ◇   ◇",x+a/2-f.width("◇   ◇   ◇")/2,y+6,Glass.ink(),false); },()->{}) {
            @Override protected void background(GuiGraphicsExtractor g) { Glass.layer(g,getX(),getY(),getWidth(),getHeight()); }
        });
        popup("Popup","表示",GlassPopup.Kind.DROPDOWN,"A","B","C");
        var gameModes = List.of(
            GlassMenuItem.action("サバイバル",()->tell("サバイバル")).withChecked(true),
            GlassMenuItem.action("クリエイティブ",()->tell("クリエイティブ")),
            GlassMenuItem.action("スペクテイター",()->tell("スペクテイター")));
        var difficulties = List.of(
            GlassMenuItem.action("ピースフル",()->tell("ピースフル")),
            GlassMenuItem.action("イージー",()->tell("イージー")),
            GlassMenuItem.action("ノーマル",()->tell("ノーマル")).withChecked(true),
            GlassMenuItem.action("ハード",()->tell("ハード")));
        var worldMenu = List.of(
            GlassMenuItem.action("ワールドを開く",()->tell("ワールドを開く")).withIcon(menuIcon("..#####..",".#.....#.","#.......#","#.......#","#########","#.......#","#.......#")),
            GlassMenuItem.submenu("ゲームモード",gameModes).withIcon(menuIcon("...#...","..###..",".#####.","#######","..###..","..###..","..###..")),
            GlassMenuItem.submenu("難易度",difficulties).withIcon(menuIcon("..#####..",".#.....#.","#..###..#","#...#...#","#..###..#",".#.....#.","..#####..")),
            GlassMenuItem.action("バックアップ",()->tell("バックアップ")).withIcon(menuIcon("..#####..",".#.....#.","#..###..#","#..#.#..#","#..###..#","#.......#","#########")),
            GlassMenuItem.separator(),
            GlassMenuItem.action("削除",()->tell("削除")).withIcon(menuIcon("..#####..","#########",".#.....#.",".#.#.#.#.",".#.#.#.#.",".#.#.#.#.",".#.....#.","..#####..")).withDestructive(true));
        cell("Menu (Side)",GlassPopup.menuTrigger(0,0,w,text("メニュー（横）"),worldMenu,GlassPopup.SubmenuStyle.SIDE));
        cell("Menu (Inline)",GlassPopup.menuTrigger(0,0,w,text("メニュー（重ね）"),worldMenu,GlassPopup.SubmenuStyle.INLINE));
        var tabs = List.of(
            GlassTabBar.Tab.of(text("Home"),pixelIcon("...#...","..###..",".#####.","#######",".##.##.",".##.##.",".##.##.")),
            GlassTabBar.Tab.of(text("Explore"),pixelIcon("..###..",".#...#.","#....##","#..##.#","###...#",".#...#.","..###..")),
            GlassTabBar.Tab.of(text("Library"),pixelIcon("#######","#..#..#","#..#..#","#..#..#","#..#..#","#######","...#...")).withBadge(3),
            GlassTabBar.Tab.of(text("Settings"),pixelIcon(".#.#.#.","..###..","###.###",".#...#.","###.###","..###..",".#.#.#."))
        );
        tabBar = addRenderableWidget(GlassTabBar.bottom(width,height,tabBarWidth(),tabs,0,i->tell(tabs.get(i).label().getString()))
            .withMinimizeBehavior(GlassTabBar.MinimizeBehavior.ON_SCROLL_DOWN));
        List<String> componentNames = cells.stream().map(Cell::label).toList();
        tabBar.setTrailingAction(GlassTabBar.Action.search(()->
            GlassPopup.openSearch(this,tabBar,text("検索…"),"UI",componentNames,idx->{
                Cell target = cells.get(idx);
                scroll = Math.clamp(target.top-52,0,maxScroll);
                scroll(0);
                tabBar.onScrollOffset(scroll,maxScroll);
                tell(target.label);
            })));
        updateMaxScroll();
        scroll(0);
        tabBar.onScrollOffset(scroll,maxScroll);
    }

    private static GlassMenuItem.Icon menuIcon(String... rows) {
        return (g,x,y,color)->{
            var pose = g.pose();
            pose.pushMatrix();
            pose.translate(x-rows[0].length()/2f,y-rows.length/2f);
            for (int row=0;row<rows.length;row++) {
                String pixels = rows[row];
                for (int start=pixels.indexOf('#');start>=0;) {
                    int end = start+1;
                    while (end<pixels.length() && pixels.charAt(end)=='#') end++;
                    g.fill(start,row,end,row+1,color);
                    start = pixels.indexOf('#',end);
                }
            }
            pose.popMatrix();
        };
    }

    private static GlassTabBar.Icon pixelIcon(String... rows) {
        return (g,x,y,color,selected)->{
            var pose = g.pose();
            pose.pushMatrix();
            // Offset by exact half-size so odd-width (e.g. 7x7) icons stay geometrically centered.
            pose.translate(x-rows[0].length()/2f,y-rows.length/2f);
            for (int row=0;row<rows.length;row++) {
                String pixels = rows[row];
                for (int start=pixels.indexOf('#');start>=0;) {
                    int end = start+1;
                    while (end<pixels.length() && pixels.charAt(end)=='#') end++;
                    g.fill(start,row,end,row+1,color);
                    start = pixels.indexOf('#',end);
                }
            }
            pose.popMatrix();
        };
    }

    private int tabBarWidth() { return Math.min(width-32,268); }

    private void updateMaxScroll() {
        // Reserve bottom travel so the last row of cells can scroll cleanly above the pinned floating tab bar.
        int contentBottom = 52 + ((cells.size()+columns-1)/columns)*46;
        int barReserve = GlassTabBar.DEFAULT_HEIGHT + GlassTabBar.DEFAULT_BOTTOM_MARGIN + 20;
        maxScroll = Math.max(0,contentBottom+barReserve-height);
    }

    private void scroll(int dy) {
        scroll = Math.clamp(scroll+dy,0,maxScroll);
        for (Cell c : cells) {
            int y = c.top-scroll;
            boolean input = c.widget instanceof GlassInput;
            c.widget.setPosition(c.left+(input?8:c.widget instanceof GlassDateReel?(cellWidth-c.widget.getWidth())/2:0),y+(input?6:c.widget.getHeight()==24?-2:0));
            c.widget.setVisible(y>=38 && y+20<=height);
        }
        int w = tabBarWidth();
        tabBar.setWidth(w);
        tabBar.setPosition((width-w)/2,height-GlassTabBar.DEFAULT_BOTTOM_MARGIN-GlassTabBar.DEFAULT_HEIGHT);
        tabBar.setVisible(true);
    }

    @Override public boolean mouseScrolled(double x,double y,double sx,double sy) {
        if (super.mouseScrolled(x,y,sx,sy)) return true;
        if (sy==0) return false;
        scroll(sy>0?-23:23);
        if (tabBar!=null) tabBar.onScrollOffset(scroll,maxScroll);
        return true;
    }

    @Override protected void repositionElements() {
        if (cells.isEmpty() || columns!=Math.clamp((width-16)/148,1,4) || cells.getFirst().left!=(width-columns*(cellWidth+12)+12)/2)
            rebuildWidgets();
        else {
            updateMaxScroll();
            scroll(0);
            if (tabBar!=null) tabBar.onScrollOffset(scroll,maxScroll);
        }
    }

    private void drawMap(GuiGraphicsExtractor g) {
        g.fill(0,0,width,height,0xffe4ebf3);
        var pose=g.pose();
        pose.pushMatrix();
        pose.rotate(-0.22f);
        for (int x=-height;x<width;x+=38) {
            g.fill(x,0,x+3,width+height,0xffc2cbd7);
        }
        for (int y=0;y<width+height;y+=29) {
            g.fill(-height,y,width,y+2,0xffc2cbd7);
        }
        pose.popMatrix();
        for (int x=0;x<width;x+=156) {
            pose.pushMatrix();
            pose.translate(x+32,0).rotate(0.31f);
            g.fill(-4,-50,6,height+50,0xff8ccdf4);
            g.fill(21,-50,30,height+50,0xffb7bfcb);
            g.fill(22,-50,29,height+50,0xffffffff);
            pose.popMatrix();
        }
        var mapFont = Glass.font();
        for (int row=0;row*58<height;row++) {
            for (int x=width/2-columns*78+112+(row%2)*90;x<width;x+=237) {
                pose.pushMatrix();
                pose.translate(x,58+row*58).rotate(0.16f).scale(1.8f);
                g.text(mapFont,"中央通り",0,0,0xff798494,false);
                pose.popMatrix();
            }
        }
        g.nextStratum();
    }

    @Override public void extractBackground(GuiGraphicsExtractor g) {
        if (map) {
            drawMap(g);
            return;
        }
        g.fill(0,0,width,height,Glass.dark()?0xff17181c:0xffffffff);
        if (grid) {
            for (int x=0;x<width;x+=20) g.fill(x,0,x+4,height,0xff59b9e9);
            for (int y=0;y<height;y+=13) g.fill(0,y,width,y+2,0xfff58c64);
            g.nextStratum();
        }
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        var f = Glass.font();
        if (resetAt!=0 && System.nanoTime()>resetAt) { confirm.reset(); resetAt=0; }
        var heading=style.mode()==GlassStyle.Mode.CLEAR?title:text("Liquid Glass · "+(Glass.dark()?"Dark":"Light"));
        if (dev.liquidglass.GlassQuad.strongRefraction) heading=heading.copy().append(" · 屈折 強");
        g.text(f,heading,width/2-f.width(heading)/2,12,Glass.ink(),false);
        for (Cell c : cells) if (c.widget.isVisible())
            g.text(f,c.label,c.left+4,c.top-scroll-12,Glass.dark()?0xffcbd5e1:0xff475569,false);
        super.extractRenderState(g);
        toast.drawTopRight(g,width-8,8);
    }

    @Override public void onClose() { minecraft.gui.setScreen(parent); }
}
