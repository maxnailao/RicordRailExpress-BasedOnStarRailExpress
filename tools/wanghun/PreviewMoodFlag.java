import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import javax.imageio.ImageIO;

/** 生成亡魂头部标志展示图，像素本体采用最近邻缩放，文字独立抗锯齿。 */
public class PreviewMoodFlag {
    private static Graphics2D g;
    private static final Path ROOT = Path.of("src/main/resources/assets/noellesroles/textures/gui/sprites/hud");
    private static void text(String value, int x, int y, int size, int color) {
        g.setFont(new Font("Microsoft YaHei UI", Font.PLAIN, size));
        g.setColor(new Color(color)); g.drawString(value, x, y);
    }
    private static void sprite(Path path, int x, int y, int scale) throws Exception {
        var icon = ImageIO.read(path.toFile());
        g.drawImage(icon, x, y, icon.getWidth()*scale, icon.getHeight()*scale, null);
    }
    public static void main(String[] args) throws Exception {
        var image = new BufferedImage(960, 650, BufferedImage.TYPE_INT_RGB);
        g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(new Color(0x121116)); g.fillRect(0, 0, 960, 650);
        text("职业头部标志 · 第一版", 36, 51, 26, 0xF2E8EA);
        text("沿用原有 14 × 17 像素面具规范", 37, 82, 14, 0xA995A0);
        g.setColor(new Color(0x20191F)); g.fillRoundRect(36, 112, 310, 358, 16, 16);
        sprite(Path.of("out/wanghun-icon/mood_wanghun.png"), 79, 142, 16);
        text("16 倍放大 · 保持像素边缘", 91, 446, 14, 0xB9A4AF);
        text("亡魂", 382, 159, 34, 0xF1DDD3);
        text("暗红边框 · 苍白魂眼 · 血色封印", 384, 203, 20, 0xD98194);
        text("保留统一的暗紫面具底色与六阶边框明暗。", 384, 241, 15, 0xBCAEB8);
        text("双眼向下淌出暗红痕迹，嘴部以链节封口。", 384, 268, 15, 0xBCAEB8);
        g.setColor(new Color(0x1C1A22)); g.fillRoundRect(382, 301, 540, 128, 12, 12);
        var icon = Path.of("out/wanghun-icon/mood_wanghun.png");
        sprite(icon, 412, 321, 4); sprite(icon, 518, 338, 2); sprite(icon, 606, 347, 1);
        text("4 倍", 423, 411, 13, 0xBCAEB8);
        text("2 倍", 515, 411, 13, 0xBCAEB8);
        text("原尺寸", 591, 411, 13, 0xBCAEB8);
        text("透明背景 PNG", 708, 353, 15, 0xE8D6DF);
        text("14 × 17 像素", 708, 383, 14, 0xA995A0);
        text("现有职业参照", 37, 510, 18, 0xDDD1DA);
        String[] ids = {"pelican", "arsonist", "roulette_devil", "candlebearer"};
        String[] labels = {"鹈鹕", "纵火犯", "轮盘恶魔", "执烛人"};
        for (int i=0; i<ids.length; i++) {
            int x=46+i*229;
            g.setColor(new Color(0x1B1920)); g.fillRoundRect(x-10, 532, 214, 96, 10, 10);
            sprite(ROOT.resolve("mood_"+ids[i]+".png"), x+8, 546, 4);
            text(labels[i], x+80, 586, 17, 0xC9BBC7);
        }
        g.dispose(); ImageIO.write(image, "PNG", Path.of("out/wanghun-icon/wanghun-head-preview.png").toFile());
    }
}
