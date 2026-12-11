package io.github.l0stbyte001.screenscope;

import com.google.zxing.*;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import java.util.Map;

final class QrImageDecoder {
    static String decode(int width,int height,int[] pixels) throws ReaderException {
        var luminance=new RGBLuminanceSource(width,height,pixels);
        var hints=Map.<DecodeHintType,Object>of(DecodeHintType.TRY_HARDER,true);
        QRCodeReader reader=new QRCodeReader();
        try { return reader.decode(new BinaryBitmap(new HybridBinarizer(luminance)),hints).getText(); }
        catch(ReaderException failed) {
            reader.reset();
            return reader.decode(new BinaryBitmap(new HybridBinarizer(luminance.invert())),hints).getText();
        }
    }
}
