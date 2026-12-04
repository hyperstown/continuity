package eu.toldi.infinityforlemmy.activities;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.util.Patterns;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import eu.toldi.infinityforlemmy.R;

public class ShareDataResolverActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Intent receivedIntent = getIntent();
        String action = receivedIntent.getAction();
        String type = receivedIntent.getType();

        if (Intent.ACTION_SEND.equals(action) && type != null) {
            if ("text/plain".equals(type)) {
                CharSequence sharedText = receivedIntent.getCharSequenceExtra(Intent.EXTRA_TEXT);
                if (sharedText != null) {
                    String text = sharedText.toString();
                    if (Patterns.WEB_URL.matcher(text).matches()) {
                        String title = receivedIntent.getStringExtra(Intent.EXTRA_TITLE);
                        if (title == null || title.isEmpty()) {
                            title = receivedIntent.getStringExtra(Intent.EXTRA_SUBJECT);
                        }
                        Intent intent = new Intent(this, PostLinkActivity.class);
                        intent.putExtra(PostLinkActivity.EXTRA_LINK, text);
                        intent.putExtra(PostLinkActivity.EXTRA_TITLE, title);
                        startActivity(intent);
                    } else {
                        Intent intent = new Intent(this, PostTextActivity.class);
                        intent.putExtra(PostTextActivity.EXTRA_CONTENT, text);
                        startActivity(intent);
                    }
                } else {
                    Toast.makeText(this, R.string.no_data_received, Toast.LENGTH_SHORT).show();
                }
            } else if (type.startsWith("image/") || type.startsWith("video/")) {
                Uri mediaUri = receivedIntent.getParcelableExtra(Intent.EXTRA_STREAM);
                if (mediaUri != null) {
                    Intent intent = new Intent(this, PostImageActivity.class);
                    intent.setData(mediaUri);
                    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    startActivity(intent);
                } else {
                    int error = type.startsWith("video/") ? R.string.no_video_path_received : R.string.no_image_path_received;
                    Toast.makeText(this, error, Toast.LENGTH_SHORT).show();
                }
            } else {
                Toast.makeText(this, R.string.cannot_handle_intent, Toast.LENGTH_SHORT).show();
            }
        } else {
            Toast.makeText(this, R.string.cannot_handle_intent, Toast.LENGTH_SHORT).show();
        }

        finish();
    }
}
