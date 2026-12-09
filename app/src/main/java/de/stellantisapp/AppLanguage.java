package de.stellantisapp;

import android.content.Context;
import android.content.res.Configuration;
import android.os.LocaleList;
import java.util.Locale;

/** An explicit in-app language preference, independent of the MyOpel account country. */
final class AppLanguage {
    private static final String PREFS="app_language",KEY="language";
    static Context wrap(Context base){
        String language=base.getSharedPreferences(PREFS,0).getString(KEY,"de");
        AppText.language(language);
        Locale locale=AppText.locale();Locale.setDefault(locale);
        Configuration configuration=new Configuration(base.getResources().getConfiguration());
        configuration.setLocales(new LocaleList(locale));configuration.setLayoutDirection(locale);
        return base.createConfigurationContext(configuration);
    }
    static boolean save(Context context,String language){
        if(!context.getSharedPreferences(PREFS,0).edit().putString(KEY,language).commit())return false;
        AppText.language(language);Locale.setDefault(AppText.locale());return true;
    }
}
