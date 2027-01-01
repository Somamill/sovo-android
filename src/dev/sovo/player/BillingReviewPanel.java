package dev.sovo.player;

import android.app.Activity;
import android.app.AlertDialog;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.Locale;

/** Test-only dialog reachable solely from the signed/isolated commerce mock
 * profile's idle Library controls. No SDK client, receipt data, or live flow. */
final class BillingReviewPanel {
    static AlertDialog show(Activity host) {
        if (!CommerceBuild.MOCK || !CommercePilot.MOCK_PACKAGE.equals(host.getPackageName()))
            return null;
        BillingReviewScenarios fixture = new BillingReviewScenarios();
        LinearLayout column = new LinearLayout(host);
        column.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll = new ScrollView(host);
        scroll.addView(column);
        TextView status = new TextView(host);
        column.addView(status);
        TextView price = new TextView(host);
        Locale locale = host.getResources().getConfiguration().getLocales().get(0);
        price.setText(host.getString(R.string.billing_review_fixture_price,
            BillingReviewScenarios.fixturePrice(locale)));
        column.addView(price);
        Button restore = add(host,column,R.string.billing_review_restore);
        Button pending = add(host,column,R.string.billing_review_pending_action);
        Button complete = add(host,column,R.string.billing_review_complete);
        Button cancel = add(host,column,R.string.billing_review_cancel);
        Button refund = add(host,column,R.string.billing_review_refund);
        Button account = add(host,column,R.string.billing_review_switch);
        Runnable render = () -> {
            int description;
            switch (fixture.status()) {
                case FREE: description = R.string.billing_review_free; break;
                case PAID: description = R.string.billing_review_paid; break;
                case PENDING: description = R.string.billing_review_pending; break;
                default: description = R.string.billing_review_unknown;
            }
            status.setText(host.getString(fixture.accountB()
                ? R.string.billing_review_account_b : R.string.billing_review_account_a)
                + "\n" + host.getString(description));
            pending.setEnabled(fixture.status() == BillingReconciliation.Entitlement.FREE);
            complete.setEnabled(fixture.status() == BillingReconciliation.Entitlement.PENDING
                || fixture.status() == BillingReconciliation.Entitlement.FREE);
            refund.setEnabled(fixture.status() == BillingReconciliation.Entitlement.PAID);
        };
        restore.setOnClickListener(v -> { fixture.restore(); render.run(); });
        pending.setOnClickListener(v -> { fixture.pendingFixture(); render.run(); });
        complete.setOnClickListener(v -> { fixture.completeFixture(); render.run(); });
        cancel.setOnClickListener(v -> { fixture.cancelFixture(); render.run(); });
        refund.setOnClickListener(v -> { fixture.refundFixture(); render.run(); });
        account.setOnClickListener(v -> { fixture.toggleAccount(); render.run(); });
        render.run();
        return new AlertDialog.Builder(host).setTitle(R.string.billing_review_title)
            .setView(scroll).setNegativeButton(android.R.string.cancel,null).show();
    }
    private static Button add(Activity host, LinearLayout parent, int text) {
        Button button = new Button(host);
        button.setAllCaps(false);
        button.setText(text);
        button.setMinHeight(Math.round(48 * host.getResources().getDisplayMetrics().density));
        parent.addView(button);
        return button;
    }
}
