import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.util.Base64;
import javax.imageio.ImageIO;

// Use the runner's stock JDK to generate small previews of synthetic emulator data.
class HomePreview {
    public static void main(String[] args) throws Exception {
        for (String name : args) {
            File file = new File("screenshots", name + ".png");
            if (!file.exists()) continue;
            BufferedImage src = ImageIO.read(file);
            int width = 220;
            int height = width * src.getHeight() / src.getWidth();
            BufferedImage out = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
            var graphics = out.createGraphics();
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            graphics.drawImage(src, 0, 0, width, height, null);
            graphics.dispose();
            var buffer = new ByteArrayOutputStream();
            ImageIO.write(out, "jpg", buffer);
            String data = Base64.getEncoder().encodeToString(buffer.toByteArray());
            for (int i = 0; i < data.length(); i += 3800) {
                System.out.println("::notice::VIEW " + name + " " + (i / 3800) + " " +
                        data.substring(i, Math.min(i + 3800, data.length())));
            }
        }
    }
}
