package de.stellantisapp;

/** Initialize the persisted language before activities, jobs, receivers or services run. */
public final class VehicleApplication extends android.app.Application {
    @Override protected void attachBaseContext(android.content.Context base){super.attachBaseContext(AppLanguage.wrap(base));}
}
