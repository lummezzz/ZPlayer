import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** 一次性工具：把 icon.png 转成各密度的 mipmap + 自适应图标前景层。 */
public class IconGen {

    public static void main(String[] args) throws Exception {
        File srcFile = new File(args[0]);
        File resDir = new File(args[1]);
        BufferedImage src = ImageIO.read(srcFile);
        System.out.println("source: " + src.getWidth() + "x" + src.getHeight());

        int bg = src.getRGB(2, 2);
        Color bgColor = new Color(bg, true);
        System.out.printf("corner color: #%02X%02X%02X (alpha %d)%n",
                bgColor.getRed(), bgColor.getGreen(), bgColor.getBlue(), bgColor.getAlpha());

        // 找出黑色主体的边界，用来决定前景层缩放比例
        int minX = src.getWidth(), maxX = 0, minY = src.getHeight(), maxY = 0;
        for (int y = 0; y < src.getHeight(); y += 3) {
            for (int x = 0; x < src.getWidth(); x += 3) {
                int p = src.getRGB(x, y);
                int r = (p >> 16) & 0xFF, g = (p >> 8) & 0xFF, b = p & 0xFF;
                if (r < 100 && g < 100 && b < 100) {
                    if (x < minX) minX = x;
                    if (x > maxX) maxX = x;
                    if (y < minY) minY = y;
                    if (y > maxY) maxY = y;
                }
            }
        }
        System.out.printf("dark bbox: %d,%d - %d,%d (%.1f%% of canvas)%n",
                minX, minY, maxX, maxY, 100.0 * (maxX - minX) / src.getWidth());

        String[] buckets = {"mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi"};
        int[] launcher = {48, 72, 96, 144, 192};
        int[] foreground = {108, 162, 216, 324, 432};

        for (int i = 0; i < buckets.length; i++) {
            File dir = new File(resDir, "mipmap-" + buckets[i]);
            dir.mkdirs();
            save(square(src, launcher[i], null, 1.0f), new File(dir, "ic_launcher.png"));
            save(square(src, launcher[i], null, 1.0f), new File(dir, "ic_launcher_round.png"));
            // 前景层：主体留出安全区，四周填成与背景同色，避免自适应遮罩下被切角
            save(square(src, foreground[i], bgColor, 0.92f),
                    new File(dir, "ic_launcher_foreground.png"));
        }
        System.out.println("done");
    }

    /** 生成 size×size 的方形图；bg 为 null 时铺满，否则先填底色再按 scale 居中绘制。 */
    private static BufferedImage square(BufferedImage src, int size, Color bg, float scale) {
        BufferedImage out = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        if (bg != null) g.setColor(bg);
        else g.setColor(new Color(0, 0, 0, 0));
        g.fillRect(0, 0, size, size);
        int inner = Math.round(size * scale);
        int off = (size - inner) / 2;
        g.drawImage(src, off, off, inner, inner, null);
        g.dispose();
        return out;
    }

    private static void save(BufferedImage img, File file) throws Exception {
        ImageIO.write(img, "PNG", file);
        System.out.println("  " + file.getName() + " " + img.getWidth() + "px -> " + file.getParentFile().getName());
    }
}
