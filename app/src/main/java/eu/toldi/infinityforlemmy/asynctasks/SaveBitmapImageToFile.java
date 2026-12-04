package eu.toldi.infinityforlemmy.asynctasks;

import android.graphics.Bitmap;
import android.os.Handler;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.concurrent.Executor;

public class SaveBitmapImageToFile {

    public static void SaveBitmapImageToFile(Executor executor, Handler handler, Bitmap resource, String cacheDirPath, String fileName,
                                             SaveBitmapImageToFileListener saveBitmapImageToFileListener) {
        executor.execute(() -> {
            File imageFile = new File(cacheDirPath, fileName);
            try (OutputStream outputStream = new FileOutputStream(imageFile)) {
                if (!resource.compress(Bitmap.CompressFormat.JPEG, 100, outputStream)) {
                    handler.post(saveBitmapImageToFileListener::saveFailed);
                    return;
                }
            } catch (IOException e) {
                handler.post(saveBitmapImageToFileListener::saveFailed);
                return;
            }
            handler.post(() -> saveBitmapImageToFileListener.saveSuccess(imageFile));
        });
    }

    public interface SaveBitmapImageToFileListener {
        void saveSuccess(File imageFile);
        void saveFailed();
    }
}
