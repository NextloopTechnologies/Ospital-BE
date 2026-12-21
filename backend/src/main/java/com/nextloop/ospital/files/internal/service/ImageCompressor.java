package com.nextloop.ospital.files.internal.service;

import com.nextloop.ospital.platform.error.ApiException;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import org.springframework.stereotype.Component;

/** Re-encodes every uploaded image to lossy WebP, quality 85 (the PoC used sharp). */
@Component
class ImageCompressor {
  static final String EXTENSION = ".webp";
  static final String MIME = "image/webp";
  private static final float QUALITY = 0.85f;

  byte[] toWebp(byte[] original) {
    BufferedImage image;
    try {
      image = ImageIO.read(new ByteArrayInputStream(original));
    } catch (IOException | RuntimeException e) {
      throw ApiException.badRequest("The image could not be read");
    }
    if (image == null) {
      throw ApiException.badRequest("The image could not be read");
    }
    ImageWriter writer = ImageIO.getImageWritersByMIMEType(MIME).next();
    try (var out = new ByteArrayOutputStream();
        var ios = ImageIO.createImageOutputStream(out)) {
      ImageWriteParam param = writer.getDefaultWriteParam();
      param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
      param.setCompressionType("Lossy");
      param.setCompressionQuality(QUALITY);
      writer.setOutput(ios);
      writer.write(null, new IIOImage(image, null, null), param);
      ios.flush();
      return out.toByteArray();
    } catch (IOException e) {
      throw new java.io.UncheckedIOException(e);
    } finally {
      writer.dispose();
    }
  }
}
