package io.github.l0stbyte001.screenscope;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.net.wifi.WifiNetworkSuggestion;
import android.provider.Settings;
import java.util.ArrayList;

final class QrActions {
    static Intent browserIntent(Context context,Uri uri) {
        Intent probe=new Intent(Intent.ACTION_VIEW,Uri.parse("https://example.invalid/")).addCategory(Intent.CATEGORY_BROWSABLE);
        var r=context.getPackageManager().resolveActivity(probe,android.content.pm.PackageManager.MATCH_DEFAULT_ONLY);
        if(r==null || r.activityInfo==null || "android".equals(r.activityInfo.packageName)) return null;
        return new Intent(Intent.ACTION_VIEW,uri).addCategory(Intent.CATEGORY_BROWSABLE).setPackage(r.activityInfo.packageName);
    }
    static Intent wifiIntent(QrPayload payload) {
        var wifi=payload.wifi();
        var suggestion=new WifiNetworkSuggestion.Builder().setSsid(wifi.getSsid()).setIsHiddenSsid(wifi.isHidden());
        switch(QrPayload.encryption(wifi)) {
            case "SAE","WPA3" -> suggestion.setWpa3Passphrase(wifi.getPassword());
            case "WPA","WPA2" -> suggestion.setWpa2Passphrase(wifi.getPassword());
        }
        var list=new ArrayList<WifiNetworkSuggestion>();
        list.add(suggestion.build());
        return new Intent(Settings.ACTION_WIFI_ADD_NETWORKS).putParcelableArrayListExtra(Settings.EXTRA_WIFI_NETWORK_LIST,list);
    }
    static String describe(QrPayload payload) {
        if(payload.web()!=null) return "Web link\n\n"+payload.web();
        if(payload.usableWifi()) return "Wi-Fi network\n\n"+payload.wifi().getSsid()+"\nAndroid can add this network after you confirm.";
        return (payload.wifi()!=null?"Unsupported Wi-Fi details.":"No supported action.")+"\n\nRaw data\n"+payload.raw();
    }
}
