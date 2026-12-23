package dev.liquidglass;

import com.mojang.blaze3d.pipeline.RenderTarget;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.client.Screenshot;

public final class Shots {
    public static boolean watchRebound;
    public static final Path DIR = Path.of("screenshots");
    public static volatile String request;
    public static String name;
    public static boolean isolated;
    public static long frameTime;
    private static Clip clip;
    private static long prev;
    private record Clip(String scene,int x,int y,int w,int h,long start) {}

    public static void record(String scene,int x,int y,int w,int h) {
        clip = new Clip(scene,x,y,w,h,System.nanoTime());
        prev = -50;
    }

    public static void sample(RenderTarget target) {
        var c = clip;
        if (c==null) return;
        long elapsed = (System.nanoTime()-c.start())/1000000;
        int duration = switch(c.scene()) {
            case "action" -> 3900;
            case "actionFail" -> 2000;
            case "menuOpen" -> 1100;
            case "galleryMenuSide" -> 4600;
            case "galleryMenuInline" -> 3600;
            case "counter","badge","swap","reveal","dropdown","dropdownClose","selectClose","popoverClose" -> 1000;
            case "menuClose" -> 850;
            case "gather" -> 1550;
            default -> 700;
        };
        if (elapsed>duration) { clip=null; return; }
        int step = (c.scene().equals("galleryMenuSide") || c.scene().equals("galleryMenuInline")) ? 25 : 40;
        if (elapsed-prev<step) return;
        prev = elapsed;
        var out = DIR.resolve(c.scene()+"-motion-"+c.start()+"-"+elapsed+".png");
        Screenshot.takeScreenshot(target,image->{
            try (image; var crop=new com.mojang.blaze3d.platform.NativeImage(c.w(),c.h(),false)) {
                image.copyRect(crop,c.x(),c.y(),0,0,c.w(),c.h(),false,false);
                crop.writeToFile(out);
            } catch(IOException error) { throw new UncheckedIOException(error); }
        });
    }

    public static void save(RenderTarget target, String suffix) {
        Path output = DIR.resolve(name + "-" + suffix + ".png");
        Screenshot.takeScreenshot(target, image -> {
            try (image) {
                Files.createDirectories(DIR);
                image.writeToFile(output);
                System.out.println("Saved " + output);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
    }
}
