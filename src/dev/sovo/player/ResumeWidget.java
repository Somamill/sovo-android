package dev.sovo.player;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;
import android.os.Bundle;

/** A private, offline resume shortcut. Launcher hosts receive no book data. */
public final class ResumeWidget extends AppWidgetProvider {
    private static final int OPEN_LIBRARY_REQUEST = 100;
    private static final int RESUME_REQUEST = 101;

    @Override public void onUpdate(Context context, AppWidgetManager manager, int[] widgetIds) {
        update(context, manager, widgetIds);
    }

    @Override public void onAppWidgetOptionsChanged(Context context, AppWidgetManager manager,
            int widgetId, Bundle newOptions) {
        update(context, manager, new int[] { widgetId });
    }

    static void refresh(Context context) {
        // Widget delivery must not interrupt playback or a library mutation.
        try {
            AppWidgetManager manager = AppWidgetManager.getInstance(context);
            if (manager == null) return;
            int[] ids = manager.getAppWidgetIds(new ComponentName(context, ResumeWidget.class));
            if (ids.length > 0) update(context, manager, ids);
        } catch (RuntimeException unavailableHost) {
            // A future launcher update or playback/library event can retry.
        }
    }

    private static void update(Context context, AppWidgetManager manager, int[] ids) {
        if (ids.length == 0) return;
        boolean resume = false;
        try {
            resume = ResumeSelection.shouldResume(new Books(context).latestPlayed());
        } catch (RuntimeException unavailableLibrary) {
            // Leave the user a safe way to open the library.
        }
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_resume);
        Intent library = new Intent(context, LibraryActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent open = PendingIntent.getActivity(context, OPEN_LIBRARY_REQUEST, library,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        PendingIntent action = resume ? PendingIntent.getForegroundService(context, RESUME_REQUEST,
            new Intent(context, PlaybackService.class).setAction(PlaybackService.RESUME_LATEST),
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE) : open;
        views.setTextViewText(R.id.widget_action, context.getText(resume ? R.string.widget_resume : R.string.library));
        views.setOnClickPendingIntent(R.id.widget_action, action);
        views.setOnClickPendingIntent(R.id.widget_title, open);
        manager.updateAppWidget(ids, views);
    }
}
