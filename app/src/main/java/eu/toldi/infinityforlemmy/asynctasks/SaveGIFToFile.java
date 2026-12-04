package eu.toldi.infinityforlemmy.asynctasks;

import android.os.Handler;

import com.bumptech.glide.load.resource.gif.GifDrawable;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.util.concurrent.Executor;

public class SaveGIFToFile {

    public static void saveGifToFile(Executor executor, Handler handler, GifDrawable resource,
                                     String cacheDirPath, String fileName,
                                     SaveGIFToFileAsyncTaskListener saveImageToFileAsyncTaskListener) {
        executor.execute(() -> {
            File imageFile = new File(cacheDirPath, fileName);
            try (FileOutputStream stream = new FileOutputStream(imageFile)) {
                ByteBuffer buffer = resource.getBuffer().duplicate();
                buffer.rewind();
                FileChannel channel = stream.getChannel();
                while (buffer.hasRemaining()) {
                    channel.write(buffer);
                }
            } catch (IOException e) {
                handler.post(saveImageToFileAsyncTaskListener::saveFailed);
                return;
            }
            handler.post(() -> saveImageToFileAsyncTaskListener.saveSuccess(imageFile));
        });
    }

    public interface SaveGIFToFileAsyncTaskListener {
        void saveSuccess(File imageFile);
        void saveFailed();
    }
}
