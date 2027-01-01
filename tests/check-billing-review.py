#!/usr/bin/env python3
import re
from pathlib import Path
import xml.etree.ElementTree as ET
import unittest

root = Path(__file__).resolve().parents[1]
def read(path):
    return (root / path).read_text()

class BillingReview(unittest.TestCase):
    def test_localized_fixture_labels(self):
        paths = list((root / 'res').glob('values*/billing_review.xml'))
        self.assertEqual(len(paths), 12)
        baseline = {v.attrib['name']: v.text for v in ET.parse(root/'res/values/billing_review.xml').getroot()}
        self.assertEqual(len(baseline),15)
        for p in paths:
            labels = {v.attrib['name']: v.text for v in ET.parse(p).getroot()}
            self.assertEqual(set(labels),set(baseline))
            for k,value in labels.items():
                self.assertTrue(value.strip())
                self.assertEqual(re.findall(r'%\d+\$[a-z]',value),re.findall(r'%\d+\$[a-z]',baseline[k]))
        view = read('src/dev/sovo/player/BillingReviewPanel.java') + read('src/dev/sovo/player/CommercePilotPanel.java')
        self.assertEqual(set(re.findall(r'R\.string\.(billing_review_\w+)',view)),set(baseline))

    def test_isolation(self):
        for manifest in ('AndroidManifest.xml','AndroidManifest.commerce-test.xml'):
            data = read(manifest)
            self.assertNotIn('com.android.vending.BILLING',data)
            self.assertNotIn('android.permission.INTERNET',data)
        build = read('build.sh')
        self.assertIn('mock=false',build)
        self.assertIn('src/dev/sovo/player/*.java',build)
        self.assertNotIn('billing-candidate',build)
        panel = read('src/dev/sovo/player/CommercePilotPanel.java')
        self.assertIn('if (!controlsAvailable() || (billingReview',panel)
        self.assertIn('(!resumed || !libraryIdle) && billingReview != null',panel)
        review = read('src/dev/sovo/player/BillingReviewPanel.java')
        self.assertIn('!CommerceBuild.MOCK || !CommercePilot.MOCK_PACKAGE.equals(host.getPackageName())',review)
        self.assertNotIn('BillingClient',review)
        for p in (root/'src/dev/sovo/player').glob('*.java'):
            self.assertNotIn('com.android.billingclient',p.read_text())
        adapter = read('billing-candidate/sdk/dev/sovo/player/PlayBillingReviewAdapter.java')
        for marker in ('queryPurchasesAsync','queryProductDetailsAsync','getFormattedPrice','launchBillingFlow','getRentalDetails','getPreorderDetails','setObfuscatedAccountId'):
            self.assertIn(marker,adapter)
        self.assertNotIn('newBuilder(host)',adapter)
        self.assertNotIn('acknowledgePurchase(',adapter)
        self.assertNotIn('consumeAsync(',adapter)

if __name__=='__main__':
    unittest.main(verbosity=2)
