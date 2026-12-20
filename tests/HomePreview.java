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
            int width = 320;
            int height = width * src.getHeight() / src.getWidth();
            BufferedImage out = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
            var graphics = out.createGraphics();
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            graphics.drawImage(src, 0, 0, width, height, null);
            graphics.dispose();
            var buffer = new ByteArrayOutputStream();
            ImageIO.write(out, "jpg", buffer);
            System.out.println("::notice title=Home preview::" + name + ".jpg " +
                    Base64.getEncoder().encodeToString(buffer.toByteArray()));
        }
    }
}
