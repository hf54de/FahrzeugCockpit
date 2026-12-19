package de.stellantisapp;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.graphics.Bitmap;
import android.text.InputType;
import android.view.View;
import android.widget.*;
import org.json.JSONObject;
import java.time.OffsetDateTime;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;

public final class MainActivity extends Activity {
    // Serialize refresh-token rotation even across activity recreation.
    private static final ExecutorService IO = AppRuntime.IO;
    private static final ExecutorService MEDIA = Executors.newSingleThreadExecutor();
    private static final ExecutorService LOCAL = Executors.newSingleThreadExecutor();
    private static final int BG = 0xff141619, PANEL = 0xff22262b, MUTED = 0xffb0b7c1, ACCENT = 0xffffd633;
    private LinearLayout root, content;
    private TextView message, batteryText, rangeText, timestampText, chargingText;
    private ProgressBar progress, batteryBar;
    private EditText codeField;
    private Spinner countries, vehiclesSpinner;
    private StellantisClient client;
    private JSONObject config;
    private final List<View> controls = new ArrayList<>();
    private List<String> countryCodes;
    private List<StellantisClient.Vehicle> vehicles = new ArrayList<>();
    private StellantisClient.Vehicle current;
    private PendingAuthorization pendingAuthorization;
    private String queuedBrowserCallback;
    private boolean busy,dataFetchInFlight;
    private boolean queuedLoginNotice;
    private RemoteAuthorization remoteAuthorization;
    private boolean remoteReady,remoteChecked,remoteWizard,remoteSetupQueued;
    private String lastCommand=AppText.text("Noch kein Befehl");
    private String commandInFlight="";
    private RemoteCommandRunner commandRunner;
    private EditText smsInput,pinInput;
    private final VehicleEvents vehicleEvents=new VehicleEvents();
    private RemoteEventConnection liveConnection;
    private String liveState="";
    private String vehicleListWarning="";
    private long liveGeneration;
    private boolean resumed;
    private Runnable afterNotifications;
    private Runnable afterNotificationsDenied;
    private Runnable pendingPermissionOutcome;
    private AppUpdater updater;
    private DashboardView dashboard;
    private volatile VehicleSnapshot snapshot;
    private JSONObject lastTrip;
    private String tripVehicleId="";
    private long tripFetchedAt;
    private String tripFailure="";
    private Bitmap vehiclePicture;
    private String pictureRequestedFor = "";
    private BatteryHistory history;
    private HistorySelection historySelection=HistorySelection.today();
    private HistoryRange historyRange=historySelection.resolve(LocalDate.now());
    private List<BatteryHistory.Point> historyPoints = new ArrayList<>();
    private final Handler polling = new Handler(Looper.getMainLooper());
    private final Runnable refreshTick = new Runnable() {
        @Override public void run() {
            if (dashboard != null && current != null && !busy) fetchBattery();
            polling.postDelayed(this, 60000);
        }
    };

    @Override protected void attachBaseContext(android.content.Context base){super.attachBaseContext(AppLanguage.wrap(base));}

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        updater=new AppUpdater(this);
        CrashReporter.install(this);
        new CommandJournal(this).initialize();
        captureLoginNotice(getIntent());
        historySelection=HistorySelection.restore(getSharedPreferences("dashboard",0).getString("history_selection",""));
        historyRange=historySelection.resolve(LocalDate.now());
        try (java.io.InputStream input = getAssets().open("opel.json")) {
            java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int length;
            while ((length = input.read(buffer)) != -1) bytes.write(buffer, 0, length);
            config = new JSONObject(bytes.toString("UTF-8").replace("\uFEFF", ""));
            loadCountryCodes();
            client = new StellantisClient(config, new HttpsTransport(this), new SecureSessionStore(this));
            remoteAuthorization = new RemoteAuthorization(client,new SecureSessionStore(this,"remote_session","stellantis_remote_v1"),new OtpHttpsExchange());
            history = new BatteryHistory(getApplicationContext());
            BackgroundJobs.restore(this);
            pendingAuthorization = new PendingAuthorization(new SecureSessionStore(this, "pending_login", "stellantis_pending_v1"));
            if (getIntent().getData() != null) {
                queuedBrowserCallback = getIntent().getData().toString();
                getIntent().setData(null);
            }
            showStarting();
            restoreSavedSession();
        } catch (Exception e) {
            scaffold();
            text(AppText.text("Die App-Konfiguration konnte nicht geladen werden."), 18, Color.WHITE);
        }
    }
    private void restoreSavedSession(){
            job(AppText.text("Gespeicherte Anmeldung prüfen …"),false,LOCAL, () -> {
                boolean saved = client.hasSession();
                StellantisClient.Vehicle remembered=saved?new BackgroundSettings(this).selected():null;
                List<BatteryHistory.Point> storedHistory=new ArrayList<>();
                if(remembered!=null)try{history.recoverCharges(remembered.id,System.currentTimeMillis());storedHistory=history.range(remembered.id,historyRange);}catch(Exception ignored){}
                List<BatteryHistory.Point> restoredHistory=storedHistory;
                try{remoteReady = remoteAuthorization.enrolled();}catch(Exception ignored){remoteReady=false;}
                return () -> {
                    if (saved) {
                        current=remembered;historyPoints=restoredHistory;
                        if(current!=null){vehicles=Collections.singletonList(current);restoreVehicleValues();}
                        showDashboard();loadPicture();if(current==null)loadVehicles();else fetchBattery();
                    }
                    else{showLogin();info(AppText.text("Melde dich mit deinem MyOpel-Konto an."));}
                };
            });
    }
    private boolean starting;
    private void showStarting(){starting=true;scaffold(DiagnosticData.text("APP WIRD GESTARTET","STARTING APP"));}
    private void startupFailure(String message){
        showStarting();info(message);
        button(DiagnosticData.text("Erneut versuchen","Try again"),true,()->restoreSavedSession());
        button(AppText.text("Bei MyOpel anmelden"),false,()->showLogin());
    }
    private void allowScreenCapture(){getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);}
    private void releaseInput(){
        View focused=getCurrentFocus();
        if(root!=null)root.requestFocus();
        if(focused!=null){focused.clearFocus();android.view.inputmethod.InputMethodManager keyboard=getSystemService(android.view.inputmethod.InputMethodManager.class);
            if(keyboard!=null)keyboard.hideSoftInputFromWindow(focused.getWindowToken(),0);}
        allowScreenCapture();
    }
    private void scaffold(){scaffold(AppText.text("MYOPEL · ANMELDUNG & AKKUSTAND"));}
    private void scaffold(String subtitleText) {
        allowScreenCapture();
        controls.clear();
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setFocusableInTouchMode(true);
        root.setBackgroundColor(BG);
        root.setPadding(dp(20), dp(20), dp(20), dp(20));
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int top, bottom;
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets safe = insets.getInsets(android.view.WindowInsets.Type.systemBars() | android.view.WindowInsets.Type.ime());
                top = safe.top; bottom = safe.bottom;
            } else {
                top = insets.getSystemWindowInsetTop(); bottom = insets.getSystemWindowInsetBottom();
            }
            root.setPadding(dp(20), dp(20) + top, dp(20), dp(20) + bottom);
            return insets;
        });
        setContentView(root);
        TextView title = new TextView(this);
        title.setText("FahrzeugCockpit"); title.setTextColor(Color.WHITE); title.setTextSize(27); title.setTypeface(null, Typeface.BOLD);
        LinearLayout heading=new LinearLayout(this);heading.setGravity(android.view.Gravity.CENTER_VERTICAL);
        heading.addView(title,new LinearLayout.LayoutParams(0,-2,1));TextView menu=new TextView(this);menu.setText("⋮");menu.setTextSize(26);menu.setTextColor(Color.WHITE);menu.setGravity(android.view.Gravity.CENTER);menu.setContentDescription(AppText.text("Einstellungen, Updates und Hilfe"));heading.addView(menu,new LinearLayout.LayoutParams(dp(48),dp(48)));menu.setOnClickListener(v->accountMenu(menu));TouchFeedback.apply(menu);root.addView(heading);
        TextView subtitle = new TextView(this);
        subtitle.setText(subtitleText); subtitle.setTextColor(ACCENT); subtitle.setTextSize(11); subtitle.setPadding(0, dp(6), 0, dp(14));
        root.addView(subtitle);
        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setIndeterminate(true); progress.setVisibility(View.INVISIBLE);
        root.addView(progress, new LinearLayout.LayoutParams(-1, dp(4)));
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(content);
        message = text("", 14, MUTED);
    }
    private TextView text(String value, int size, int color) {
        TextView view = new TextView(this);
        view.setText(value); view.setTextSize(size); view.setTextColor(color);
        view.setPadding(0, dp(12), 0, dp(10));
        content.addView(view);
        return view;
    }
    private Button button(String label, boolean primary, Runnable action) {
        Button view = new Button(this);
        view.setText(label); view.setAllCaps(false); view.setTextSize(15);
        view.setTextColor(primary ? BG : Color.WHITE);
        GradientDrawable shape = new GradientDrawable(); shape.setColor(primary ? ACCENT : PANEL); shape.setCornerRadius(dp(12));
        view.setBackground(shape);
        TouchFeedback.apply(view);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(54)); params.topMargin = dp(10);
        content.addView(view, params);
        view.setOnClickListener(v -> action.run()); controls.add(view);
        return view;
    }
    private void showLogin() {
        starting=false;
        stopLive();vehicleEvents.clear();vehicleListWarning="";
        remoteWizard=false;
        dashboard = null;
        snapshot = null;
        vehiclePicture = null;
        current = null;
        batteryText = null;
        scaffold();
        text(AppText.text("Mit deinem Opel verbinden"), 23, Color.WHITE);
        text(AppText.text("Die offizielle Anmeldeseite öffnet sich im Handy-Browser. Danach kehrst du zu FahrzeugCockpit zurück. Dein Passwort wird nicht von FahrzeugCockpit gespeichert."), 15, MUTED);
        text(AppText.text("Land deines MyOpel-Kontos"), 13, MUTED);
        loadCountryCodes();
        List<String> labels = new ArrayList<>();
        for (String c : countryCodes) labels.add(new Locale("", c).getDisplayCountry(AppText.locale()) + " (" + c + ")");
        countries = new Spinner(this);
        countries.setAdapter(adapter(labels)); content.addView(countries); controls.add(countries);
        button(AppText.text("Bei MyOpel anmelden"), true, this::openOfficialLogin);
        text(AppText.text("Anschließend richtet die App die Fernsteuerung ein. Den SMS-Code und deine bestehende Fernsteuerungs-PIN gibst du danach in der App ein."),15,MUTED);
        text(AppText.text("Die Anmeldung bleibt nach einem Neustart und bei App-Updates erhalten. Eine neue Anmeldung ist nur nötig, wenn die Sitzung widerrufen wurde oder abgelaufen ist und sich nicht mehr erneuern lässt."), 13, MUTED);
    }
    private void loadCountryCodes(){
        countryCodes = new ArrayList<>();
        java.util.Iterator<String> keys = config.optJSONObject("configs").keys();
        while (keys.hasNext()) countryCodes.add(keys.next());
        Collections.sort(countryCodes);
        countryCodes.remove("DE"); countryCodes.add(0, "DE");
    }
    private String selectedCountry() { return countryCodes.get(countries.getSelectedItemPosition()); }
    private void openOfficialLogin() {
        startBrowserLogin(selectedCountry());
    }
    private void startBrowserLogin(String country) {
        String state = UUID.randomUUID().toString();
        job(AppText.text("Browser-Anmeldung vorbereiten …"), () -> {
            String url = client.authorizationUrl(country, state);
            pendingAuthorization.start(country, state, System.currentTimeMillis());
            return () -> {
                try {
                    info(AppText.text("Anmeldung im Browser geöffnet. Falls Android nach einer App für die Rückleitung fragt, FahrzeugCockpit wählen. Ein gegebenenfalls angeforderter SMS-Code wird auf der Herstellerseite eingegeben."));
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE));
                } catch (android.content.ActivityNotFoundException e) {
                    info(AppText.text("Kein Browser gefunden. Bitte einen Browser installieren."));
                }
            };
        });
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        captureLoginNotice(intent);
        if (intent.getData() != null) {
            queuedBrowserCallback = intent.getData().toString();
            intent.setData(null);
        }
        drainBrowserCallback();drainLoginNotice();
    }
    private void captureLoginNotice(Intent intent){if(intent!=null&&intent.getBooleanExtra(AuthNotifications.EXTRA,false)){queuedLoginNotice=true;intent.removeExtra(AuthNotifications.EXTRA);}}
    private void drainLoginNotice(){
        if(!queuedLoginNotice||busy||isDestroyed()||client==null)return;queuedLoginNotice=false;
        if(AuthNotifications.required(this)){showLogin();info(AuthenticationRequiredException.message());}
        else info(AppText.text("Die Anmeldung wurde bereits erneuert."));
    }
    private void drainBrowserCallback() {
        if (busy || client == null || queuedBrowserCallback == null) return;
        String url = queuedBrowserCallback;
        queuedBrowserCallback = null;
        job(AppText.text("Browser-Anmeldung abschließen …"), () -> {
            PendingAuthorization.Result result = pendingAuthorization.consume(url, client, System.currentTimeMillis());
            client.login(result.code, result.country);
            AuthNotifications.resolved(this);
            remoteChecked=false;
            getSharedPreferences("dashboard",0).edit().putBoolean("remote_setup_deferred",false).putBoolean("remote_setup_attempted",false).apply();
            return () -> { showDashboard(); loadVehicles(); };
        });
    }
    private void exchange(String input, String country) {
        job(AppText.text("Anmeldung abschließen …"), () -> {
            client.login(input, country);
            AuthNotifications.resolved(this);
            return () -> { showDashboard(); loadVehicles(); };
        });
    }
    private void loadVehicles() {
        StellantisClient.Vehicle known=current;
        job(AppText.text("Fahrzeuge abrufen …"),true, () -> {
            VehicleListLoader.Result result=VehicleListLoader.load(client::vehicles,known);
            List<StellantisClient.Vehicle> found=result.vehicles;
            return () -> {
                String previous = current == null ? getSharedPreferences("dashboard", 0).getString("vehicle", "") : current.id;
                vehicles = found;
                vehicleListWarning=result.cached()?AppText.text("Fahrzeugliste nicht aktualisiert: ")+safeMessage(result.failure)+AppText.text("\nZuletzt ausgewähltes Fahrzeug wird verwendet; Fahrzeugdaten werden separat abgerufen."):"";
                if(result.cached()){
                    String code=result.failure instanceof StellantisClient.ApiException?"HTTP "+((StellantisClient.ApiException)result.failure).status:"network";
                    BackgroundTrace.add(this,"Vehicle list: "+code+"; saved vehicle retained, direct status fetch follows.");
                }
                StellantisClient.Vehicle selected = null;
                for (StellantisClient.Vehicle vehicle : found) if (vehicle.id.equals(previous)) selected = vehicle;
                if (selected == null && !found.isEmpty()) selected = found.get(0);
                if (current == null || selected == null || !current.id.equals(selected.id)) {
                    stopLive();vehicleEvents.clear();
                    snapshot = null; vehiclePicture = null; historyPoints = new ArrayList<>(); pictureRequestedFor = "";
                }
                current = selected;
                if(current!=null)getSharedPreferences("dashboard",0).edit().putString("vehicle",current.id).apply();
                restoreVehicleValues();
                showDashboard();
                if (found.isEmpty()) info(AppText.text("Anmeldung erfolgreich. Im Konto wurden keine Fahrzeuge gefunden."));
                else {
                    if(result.refreshAllowed())fetchBattery();
                    else info(AppText.english()?"Request limit reached. Wait before refreshing again.":"Anfragelimit erreicht. Bitte vor einem erneuten Abruf warten.");
                    loadPicture();
                }
            };
        });
    }
    private void showDashboard() {
        starting=false;
        remoteWizard=false;
        if(dashboard!=null){bindDashboard();return;}
        controls.clear();
        dashboard = new DashboardView(this, new DashboardView.Listener() {
            @Override public void refresh() { if (current == null) loadVehicles(); else fetchBattery(true); }
            @Override public void account(View anchor) { accountMenu(anchor); }
            @Override public void command(RemoteCommand command){confirmCommand(command);}
            @Override public void limit(int delta){changeVariableLimit(delta);}
            @Override public void automatic(boolean enabled){toggleAutomaticLimit(enabled);}
            @Override public void settings(){showBackgroundSettings();}
            @Override public void monitor(){notificationAccess(()->ChargingMonitor.start(MainActivity.this));}
            @Override public void day(LocalDate day) { loadHistory(day); }
            @Override public void showHistoryRange(HistoryRange range){loadHistory(range);}
            @Override public void chooseRange(HistoryRange range){chooseHistoryRange();}
            @Override public void clearHistory(){confirmHistoryDelete();}
            @Override public void chooseDay(LocalDate day) {
                android.app.DatePickerDialog picker = new android.app.DatePickerDialog(MainActivity.this,
                        (view, year, month, date) -> loadHistory(LocalDate.of(year, month + 1, date)), day.getYear(), day.getMonthValue() - 1, day.getDayOfMonth());
                picker.getDatePicker().setMaxDate(System.currentTimeMillis()); picker.show();
            }
            @Override public void openMap(double latitude, double longitude) {
                try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("geo:" + latitude + "," + longitude + "?q=" + latitude + "," + longitude + "(Mein%20Opel)"))); }
                catch (Exception e) { info(AppText.text("Keine Karten-App gefunden.")); }
            }
        }, true);
        root = dashboard;
        android.view.WindowInsets existingInsets=getWindow().getDecorView().getRootWindowInsets();
        if(existingInsets!=null)applyDashboardInsets(root,existingInsets);
        root.setOnApplyWindowInsetsListener((v,insets)->{applyDashboardInsets(v,insets);return insets;});
        setContentView(root); bindDashboard();
    }
    private void applyDashboardInsets(View view,android.view.WindowInsets insets){
        int top,bottom;
        if(android.os.Build.VERSION.SDK_INT>=30){android.graphics.Insets safe=insets.getInsets(android.view.WindowInsets.Type.systemBars());top=safe.top;bottom=safe.bottom;}
        else{top=insets.getSystemWindowInsetTop();bottom=insets.getSystemWindowInsetBottom();}
        if(view.getPaddingTop()!=top||view.getPaddingBottom()!=bottom)view.setPadding(0,top,0,bottom);
    }
    private void bindDashboard() {
        if (dashboard == null) return;
        String id = current == null ? "" : current.id;
        if(current!=null){new BackgroundSettings(this).remember(current);new LastLockStore(getApplicationContext()).save(id,snapshot);new LastVehicleStore(getApplicationContext()).save(id,snapshot);}
        dashboard.bind(id, snapshot, vehiclePicture, historyRange, historyPoints);
        dashboard.vehicleName(getSharedPreferences("dashboard",0).getString("name_"+id,""));
        dashboard.remote(remoteReady,lastCommand);
        dashboard.remotePending(!commandInFlight.isEmpty());
        dashboard.live(liveState);
        dashboard.busy(busy,dataFetchInFlight);
    }
    private void restoreVehicleValues(){
        if(current==null||snapshot!=null)return;
        try{
            snapshot=new LastVehicleStore(getApplicationContext()).read(current.id);
            vehicleEvents.restore(new LastLockStore(getApplicationContext()).read(current.id));
            if(snapshot!=null||vehicleEvents.hasKnownLock())snapshot=vehicleEvents.apply(snapshot==null?VehicleSnapshot.parse(new JSONObject(),0):snapshot);
        }catch(Exception ignored){}
    }
    private void accountMenu(View anchor) {
        PopupMenu menu=new PopupMenu(this,anchor);
        menu.getMenu().add(0,9,0,AppText.text("Einstellungen"));menu.getMenu().add(0,11,1,AppText.text("Nach Updates suchen"));menu.getMenu().add(0,10,2,AppText.text("Hilfe"));
        menu.setOnMenuItemClickListener(item->{if(item.getItemId()==9)showBackgroundSettings();else if(item.getItemId()==11)accountAction(11);else if(item.getItemId()==10)LoginHelp.show(this);return true;});
        menu.show();
    }
    private void accountAction(int id){
        if(!MenuAvailability.allowed(id,busy)){info(AppText.text("Bitte den laufenden Vorgang abwarten."));return;}
            if (id == 1) {
                String[] names = new String[vehicles.size()]; for (int i=0;i<names.length;i++) names[i]=vehicles.get(i).label();
                new AlertDialog.Builder(this).setTitle(AppText.text("Fahrzeug wählen")).setItems(names,(dialog,which)-> {
                    ChargingMonitor.stop(this);stopLive();vehicleEvents.clear();current=vehicles.get(which); snapshot=null; vehiclePicture=null; pictureRequestedFor=""; historyPoints=new ArrayList<>();
                    getSharedPreferences("dashboard",0).edit().putString("vehicle",current.id).apply();restoreVehicleValues();bindDashboard();fetchBattery();loadPicture();
                }).setNegativeButton(AppText.text("Abbrechen"),null).show();
            } else if (id == 2) loadVehicles();
            else if (id == 3) {
                List<String> labels = new ArrayList<>(); for (String c : countryCodes) labels.add(new Locale("",c).getDisplayCountry(AppText.locale())+" ("+c+")");
                new AlertDialog.Builder(this).setTitle(AppText.text("Land deines MyOpel-Kontos")).setItems(labels.toArray(new String[0]),(dialog,position)->startBrowserLogin(countryCodes.get(position)))
                        .setNegativeButton(AppText.text("Abbrechen"),null).show();
                info(AppText.text("Die bestehende Sitzung bleibt bis zu einer erfolgreichen neuen Anmeldung erhalten."));
            } else if(id==5){
                if(remoteReady)new AlertDialog.Builder(this).setTitle(AppText.text("Fernsteuerung neu einrichten?")).setMessage(AppText.text("Dafür wird ein neuer SMS-Code angefordert. Die normale Anmeldung bleibt erhalten."))
                    .setNegativeButton(AppText.text("Abbrechen"),null).setPositiveButton(AppText.text("SMS anfordern"),(dialog,which)->job(AppText.text("SMS-Code anfordern …"),()->{remoteAuthorization.requestSms();return this::showRemoteForm;})).show();
                else startRemoteSetup();
            }
            else if(id==6) editVehicleName();
            else if(id==7) CrashReporter.show(this);
            else if(id==8) AboutDialog.show(this);
            else if(id==11) updater.check();
            else if(id==4) new AlertDialog.Builder(this).setTitle(AppText.text("Anmeldung entfernen?")).setMessage(AppText.text("Beim nächsten Mal ist eine neue Anmeldung erforderlich."))
                    .setNegativeButton(AppText.text("Abbrechen"),null).setPositiveButton(AppText.text("Abmelden"),(dialog,which)->{new BackgroundSettings(this).disable();ChargingMonitor.stop(this);BackgroundJobs.configure(this);job(AppText.text("Abmelden …"),()->{client.logout();AuthNotifications.resolved(this);remoteAuthorization.clear();remoteReady=false;remoteChecked=false;getSharedPreferences("dashboard",0).edit().putBoolean("remote_setup_deferred",false).apply();return this::showLogin;});}).show();
    }
    private void settingsAction(LinearLayout form,String label,int id,java.util.List<TextView> actions){
        TextView action=new TextView(this);action.setText(label);action.setTextColor(Color.WHITE);action.setTextSize(16);action.setGravity(android.view.Gravity.START|android.view.Gravity.CENTER_VERTICAL);action.setMinHeight(dp(48));action.setPadding(0,dp(8),0,dp(8));action.setOnClickListener(v->accountAction(id));TouchFeedback.apply(action);
        if(!MenuAvailability.allowed(id,busy)||(id==1&&vehicles.isEmpty())||(id==6&&current==null))action.setEnabled(false);
        if(!action.isEnabled())action.setAlpha(.45f);form.addView(action,new LinearLayout.LayoutParams(-1,-2));actions.add(action);
    }
    private void loadPicture() {
        if (current == null || pictureRequestedFor.equals(current.id)) return;
        StellantisClient.Vehicle selected = current; pictureRequestedFor=selected.id;
        MEDIA.execute(() -> {
            Bitmap bitmap=null; try { bitmap=VehicleMedia.picture(getApplicationContext(),selected); } catch(Exception ignored) {}
            Bitmap loaded=bitmap;
            runOnUiThread(()->{if(isDestroyed()||current==null||!current.id.equals(selected.id))return;vehiclePicture=loaded;if(dashboard!=null)dashboard.picture(loaded);});
        });
    }
    private void confirmHistoryDelete(){
        if(current==null)return;
        if(busy){info(AppText.text("Bitte den laufenden Abruf abwarten und anschließend erneut löschen."));return;}
        StellantisClient.Vehicle selected=current;
        new AlertDialog.Builder(this).setTitle(AppText.text("Batterieverlauf löschen?"))
            .setMessage(AppText.text("Der gesamte gespeicherte Batterieverlauf des ausgewählten Fahrzeugs wird gelöscht, unabhängig vom angezeigten Zeitraum. Das kann nicht rückgängig gemacht werden. Neue Messwerte werden anschließend weiter erfasst."))
            .setNegativeButton(AppText.text("Abbrechen"),null).setPositiveButton(AppText.text("Löschen"),(dialog,which)->{
                if(current==null||!selected.id.equals(current.id))return;
                if(busy){info(AppText.text("Bitte den laufenden Abruf abwarten und anschließend erneut löschen."));return;}
                job(AppText.text("Batterieverlauf löschen …"),()->{history.deleteVehicle(selected.id);return ()->{
                    if(current==null||!selected.id.equals(current.id))return;
                    historyPoints=new ArrayList<>();bindDashboard();info(AppText.text("Batterieverlauf gelöscht. Neue Messwerte werden weiterhin erfasst."));
                };});
            }).show();
    }
    private void loadHistory(LocalDate day){loadHistory(HistoryRange.day(day));}
    private void loadHistory(HistoryRange range){loadHistory(HistorySelection.fixed(range));}
    private void loadHistory(HistorySelection selection){
        if(current==null||busy)return;StellantisClient.Vehicle selected=current;HistoryRange range=selection.resolve(LocalDate.now());
        job(AppText.text("Verlauf laden …"),()->{
            List<BatteryHistory.Point> points=history.range(selected.id,range);
            if(!getSharedPreferences("dashboard",0).edit().putString("history_selection",selection.encode()).commit())throw new java.io.IOException(AppText.text("Zeitraumauswahl konnte nicht gespeichert werden."));
            return ()->{if(current==null||!selected.id.equals(current.id))return;historySelection=selection;historyRange=range;historyPoints=points;bindDashboard();info(AppText.text("Verlauf: ")+range.label());};
        });
    }
    private void chooseHistoryRange(){
        if(busy)return;
        String[] choices={AppText.text("Heute"),AppText.text("Einzelnen Tag wählen"),AppText.text("Von–bis wählen"),AppText.text("Letzte Woche · 7 Tage bis heute"),AppText.text("Letzter Monat · bis heute"),AppText.text("Letztes Quartal · 3 Monate bis heute"),AppText.text("Letztes Jahr · bis heute")};
        new AlertDialog.Builder(this).setTitle(AppText.text("Zeitraum auswählen")).setItems(choices,(dialog,which)->{
            LocalDate today=LocalDate.now();
            switch(which){case 0:loadHistory(HistorySelection.today());break;case 1:pickHistoryDate(historyRange.from,date->loadHistory(date));break;case 2:customHistoryRange();break;case 3:loadHistory(HistorySelection.preset(HistorySelection.Kind.WEEK));break;case 4:loadHistory(HistorySelection.preset(HistorySelection.Kind.MONTH));break;case 5:loadHistory(HistorySelection.preset(HistorySelection.Kind.QUARTER));break;default:loadHistory(HistorySelection.preset(HistorySelection.Kind.YEAR));}
        }).setNegativeButton(AppText.text("Abbrechen"),null).show();
    }
    private void pickHistoryDate(LocalDate date,java.util.function.Consumer<LocalDate> result){
        android.app.DatePickerDialog picker=new android.app.DatePickerDialog(this,(view,y,m,d)->result.accept(LocalDate.of(y,m+1,d)),date.getYear(),date.getMonthValue()-1,date.getDayOfMonth());
        picker.getDatePicker().setMaxDate(System.currentTimeMillis());picker.show();
    }
    private void customHistoryRange(){
        LocalDate[] dates={historyRange.from,historyRange.to};LinearLayout form=new LinearLayout(this);form.setOrientation(LinearLayout.VERTICAL);form.setPadding(dp(20),dp(8),dp(20),dp(8));
        TextView from=new TextView(this),to=new TextView(this),error=new TextView(this);
        for(TextView row:new TextView[]{from,to}){row.setTextSize(17);row.setTextColor(Color.WHITE);row.setMinHeight(dp(52));row.setGravity(android.view.Gravity.CENTER_VERTICAL);TouchFeedback.apply(row);form.addView(row);}
        error.setTextColor(ACCENT);form.addView(error);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(AppText.text("Von–bis wählen")).setView(form).setNegativeButton(AppText.text("Abbrechen"),null).setPositiveButton(AppText.text("Anzeigen"),(d,w)->loadHistory(new HistoryRange(dates[0],dates[1]))).create();
        Runnable update=()->{DateTimeFormatter format=DateTimeFormatter.ofPattern(AppText.datePattern(),AppText.locale());from.setText(AppText.text("Von: ")+dates[0].format(format)+" ▾");to.setText(AppText.text("Bis: ")+dates[1].format(format)+" ▾");boolean valid=!dates[0].isAfter(dates[1]);error.setText(valid?AppText.text("Beide gewählten Tage sind eingeschlossen."):AppText.text("Das Startdatum muss vor oder auf dem Enddatum liegen."));if(dialog.isShowing())dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(valid);};
        from.setOnClickListener(v->pickHistoryDate(dates[0],date->{dates[0]=date;update.run();}));to.setOnClickListener(v->pickHistoryDate(dates[1],date->{dates[1]=date;update.run();}));dialog.setOnShowListener(d->update.run());dialog.show();
    }
    private void fetchBattery() {
        fetchBattery(false);
    }
    private void fetchBattery(boolean manual) {
        if (current == null || busy) return;
        HistoryRange resolvedRange=historySelection.resolve(LocalDate.now());
        if(!historyRange.equals(resolvedRange)){historyRange=resolvedRange;historyPoints=new ArrayList<>();bindDashboard();}
        StellantisClient.Vehicle selected = current;
        job(AppText.text("Akkustand abrufen …"),true, () -> {
            VehicleSnapshot fresh;
            try{fresh=Diagnostics.fetch(this,client,selected,"foreground");}catch(Exception error){
                runOnUiThread(()->{if(!isDestroyed()&&dashboard!=null&&current!=null&&selected.id.equals(current.id))dashboard.connection(false);});
                throw error;
            }
            AuthNotifications.resolved(this);
            history.record(selected.id,fresh);
            List<BatteryHistory.Point> fetchedHistory=history.range(selected.id,historyRange);
            JSONObject storedTrip=new LastTripStore(getApplicationContext()).read(selected.id);
            VehicleSnapshot fetched=fresh.withTrip(storedTrip);
            runOnUiThread(()->{
                if(isDestroyed()||dashboard==null||current==null||!selected.id.equals(current.id))return;
                try{snapshot=LastVehicleStore.merge(snapshot,vehicleEvents.apply(fetched));}catch(Exception ignored){snapshot=fetched;}
                historyPoints=fetchedHistory;bindDashboard();dashboard.connection(true);
            });
            // Evaluate every fresh observation, independently of optional request scheduling.
            VehicleAutomation.evaluate(getApplicationContext(),remoteAuthorization,selected,fresh,()->!isDestroyed()&&new BackgroundSettings(this).selected(selected.id));
            return () -> {
                if(current==null||!selected.id.equals(current.id))return;
                try{snapshot=LastVehicleStore.merge(snapshot,vehicleEvents.apply(fetched));}catch(Exception ignored){snapshot=fetched;}
                historyPoints=fetchedHistory;bindDashboard();dashboard.connection(true);startMinuteMonitorIfCharging();
                String received=java.time.LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"));
                info(AppText.text("Fahrzeugdaten: ")+date(fetched.updatedAt)+AppText.text("\nServerabfrage: ")+received);
                scheduleSupplementary(selected);checkRemoteSetup();
            };
        });
    }
    private boolean supplementaryPending;
    private long liveAttemptAt;
    private void scheduleSupplementary(StellantisClient.Vehicle selected){
        if(supplementaryPending||isDestroyed())return;
        boolean needLive=remoteReady&&(liveConnection==null||!liveConnection.active())&&System.currentTimeMillis()-liveAttemptAt>=60000;
        boolean needTrip=!selected.id.equals(tripVehicleId)||System.currentTimeMillis()-tripFetchedAt>=300000;
        supplementaryPending=true;if(needLive)liveAttemptAt=System.currentTimeMillis();
        IO.execute(()->{
            JSONObject trip=null,credentials=null;String warning="";
            try{
                if(isDestroyed())return;
                if(needLive)try{credentials=remoteAuthorization.credentials();}catch(Exception error){warning=AppText.text("\nFernsteuerung: ")+safeMessage(error);}
                if(needTrip)try{trip=client.lastTrip(selected);if(trip!=null)new LastTripStore(getApplicationContext()).save(selected.id,trip);}
                catch(Exception error){warning+=AppText.text("\nLetzte Fahrt: ")+safeMessage(error);}
                finally{tripFetchedAt=System.currentTimeMillis();tripVehicleId=selected.id;}
            }catch(Exception error){BackgroundTrace.add(getApplicationContext(),DiagnosticData.text("Zusatzabfrage fehlgeschlagen: ","Supplementary request failed: ")+error.getClass().getSimpleName()+".");}
            finally{
                JSONObject updatedTrip=trip,liveCredentials=credentials;String resultWarning=warning;
                runOnUiThread(()->{
                    supplementaryPending=false;if(isDestroyed()||dashboard==null||current==null||!selected.id.equals(current.id))return;
                    if(updatedTrip!=null&&snapshot!=null)try{snapshot=snapshot.withTrip(updatedTrip);bindDashboard();}catch(Exception ignored){}
                    if(!resultWarning.isEmpty())info(DiagnosticData.text("Zusatzdaten derzeit eingeschränkt.","Supplementary data is currently limited.")+resultWarning);
                    if(liveCredentials!=null)startLive(selected,liveCredentials);
                });
            }
        });
    }
    private void notificationAccess(Runnable next){notificationAccess(next,()->info(AppText.text("Hintergrundüberwachung nicht aktiviert: Benachrichtigungen wurden nicht freigegeben.")));}
    private void notificationAccess(Runnable next,Runnable denied){
        if(ChargingMonitor.notificationsAllowed(this)){next.run();return;}
        if(afterNotifications!=null){info(AppText.text("Bitte die laufende Freigabe abschließen."));return;}
        new AlertDialog.Builder(this).setTitle(AppText.text("Benachrichtigungen freigeben"))
            .setMessage(AppText.text("Android fragt gleich nach der Erlaubnis für Benachrichtigungen. FahrzeugCockpit benötigt sie für die sichtbare Ladeüberwachung und Hinweise zum automatischen Ladestopp. Danach geht es hier weiter; deine Einstellungen bleiben geöffnet."))
            .setNegativeButton(AppText.text("Abbrechen"),(d,w)->denied.run()).setPositiveButton(AppText.text("Weiter"),(d,w)->{
                afterNotifications=next;afterNotificationsDenied=denied;
                try{requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},91);}catch(RuntimeException error){afterNotifications=null;afterNotificationsDenied=null;denied.run();}
            }).setOnCancelListener(d->denied.run()).show();
    }
    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data){
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode==ReportExport.SAVE_DOCUMENT){if(resultCode==RESULT_OK&&data!=null)ReportExport.saveDocument(this,data.getData());else getSharedPreferences("crash_report",0).edit().remove("pending_export").apply();}
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results){
        super.onRequestPermissionsResult(code,permissions,results);
        if(code==91){
            boolean granted=results.length>0&&results[0]==android.content.pm.PackageManager.PERMISSION_GRANTED;
            Runnable outcome=granted?afterNotifications:afterNotificationsDenied;afterNotifications=null;afterNotificationsDenied=null;
            if(outcome!=null){if(resumed)new Handler(Looper.getMainLooper()).post(outcome);else pendingPermissionOutcome=outcome;}
        }
    }
    private void startMinuteMonitorIfCharging(){
        if(resumed&&current!=null&&snapshot!=null&&new BackgroundSettings(this).enabled()&&"InProgress".equals(snapshot.charging))ChargingMonitor.startIfCharging(this);
    }
    private void changeVariableLimit(int delta){
        if(current==null||busy)return;BackgroundSettings settings=new BackgroundSettings(this);settings.limit(current.id,settings.limit(current.id)+delta);bindDashboard();
    }
    private void toggleAutomaticLimit(boolean enabled){
        if(current==null||busy)return;String id=current.id;BackgroundSettings settings=new BackgroundSettings(this);
        if(!enabled){settings.automatic(id,false);bindDashboard();return;}
        if(!remoteReady){new AlertDialog.Builder(this).setTitle(AppText.text("Fernsteuerung erforderlich")).setMessage(AppText.text("Bitte zuerst die Fernsteuerung einrichten.")).setPositiveButton(AppText.text("Einrichten"),(d,w)->startRemoteSetup()).setNegativeButton(AppText.text("Abbrechen"),null).show();return;}
        new AlertDialog.Builder(this).setTitle(AppText.text("Automatischen Ladestopp aktivieren?")).setMessage(AppText.text("Beim gemeldeten Ladestand ab ")+settings.limit(id)+AppText.text(" % darf FahrzeugCockpit automatisch einen Ladestopp senden. Hintergrundaufzeichnung wird ebenfalls aktiviert.\n\nWährend der Minutenüberwachung ist eine Benachrichtigung sichtbar. Android und verzögerte Fahrzeugdaten können zu Überschreitungen führen. Ohne laufende Minutenüberwachung erfolgt die Prüfung nur bei den normalen Abrufen (mindestens 15 Minuten). Die 80-%-Grenze im Fahrzeug bleibt separat.\n\nDie Minutenüberwachung endet spätestens nach fünf Stunden oder früher durch Android; danach erneut aktivieren."))
            .setNegativeButton(AppText.text("Abbrechen"),null).setPositiveButton(AppText.text("Aktivieren"),(d,w)->notificationAccess(()->{
                if(current==null||!id.equals(current.id))return;
                settings.prefs.edit().putBoolean("enabled",true).apply();settings.automatic(id,true);BackgroundJobs.configure(this);bindDashboard();
                ChargingMonitor.start(this);fetchBattery(true);
            })).show();
    }
    private Runnable settingsBusyUpdate;
    private void showBackgroundSettings(){
        BackgroundSettings settings=new BackgroundSettings(this);LinearLayout form=new LinearLayout(this);form.setOrientation(LinearLayout.VERTICAL);form.setPadding(dp(20),dp(10),dp(20),dp(12));
        TextView version=new TextView(this);version.setText("FahrzeugCockpit · Version "+AppVersion.name(this));version.setTextSize(13);version.setTextColor(MUTED);version.setPadding(0,0,0,dp(10));form.addView(version);
        TextView language=new TextView(this);language.setText(AppText.text("Sprache / Language")+" · "+(AppText.english()?"English":"Deutsch"));language.setTextColor(Color.WHITE);language.setTextSize(16);language.setMinHeight(dp(48));language.setGravity(android.view.Gravity.CENTER_VERTICAL);TouchFeedback.apply(language);form.addView(language);
        java.util.List<TextView> actions=new ArrayList<>();
        settingsAction(form,AppText.text("Fahrzeug wählen"),1,actions);settingsAction(form,AppText.text("Fahrzeugname"),6,actions);settingsAction(form,AppText.text("Fahrzeugliste neu laden"),2,actions);
        settingsAction(form,AppText.text("Bei MyOpel erneut anmelden"),3,actions);settingsAction(form,remoteReady?AppText.text("Fernsteuerung erneuern"):AppText.text("Fernsteuerung einrichten"),5,actions);settingsAction(form,AppText.text("Abmelden"),4,actions);
        Switch enabled=new Switch(this);enabled.setTextSize(16);enabled.setTextColor(Color.WHITE);enabled.setText(AppText.text("Hintergrundaufzeichnung"));enabled.setChecked(settings.enabled());form.addView(enabled);
        TextView activation=new TextView(this);activation.setTextColor(ACCENT);activation.setText(settings.enabled()?AppText.text("Hintergrundaufzeichnung aktiviert"):AppText.text("Hintergrundaufzeichnung ausgeschaltet"));activation.setPadding(0,dp(6),0,dp(8));form.addView(activation);
        TextView energy=new TextView(this);energy.setText(AppText.english()?"Android energy settings":"Android-Energieeinstellungen");energy.setTextColor(ACCENT);energy.setTextSize(16);energy.setMinHeight(dp(48));energy.setGravity(android.view.Gravity.CENTER_VERTICAL);energy.setOnClickListener(v->BackgroundPower.show(this));TouchFeedback.apply(energy);form.addView(energy);
        TextView energyHelp=new TextView(this);energyHelp.setText(AppText.english()?"Here you can configure background activity and battery optimization for FahrzeugCockpit. Your phone's power-saving features may delay background fetches.":"Hier kannst du Hintergrundaktivität und Akkuoptimierung für FahrzeugCockpit einstellen. Energiesparfunktionen deines Handys können Hintergrundabrufe verzögern.");energyHelp.setTextSize(12);energyHelp.setTextColor(MUTED);energyHelp.setPadding(0,0,0,dp(8));form.addView(energyHelp);
        TextView intervalLabel=new TextView(this);intervalLabel.setText(AppText.text("Normales Abrufintervall"));intervalLabel.setTextColor(MUTED);intervalLabel.setPadding(0,dp(10),0,dp(4));form.addView(intervalLabel);
        Spinner interval=new Spinner(this);interval.setAdapter(adapter(java.util.Arrays.asList(AppText.text("15 Minuten"),AppText.text("30 Minuten"),AppText.text("60 Minuten"))));interval.setSelection(settings.minutes()==60?2:settings.minutes()==30?1:0);interval.setMinimumHeight(dp(48));interval.setContentDescription(AppText.text("Normales Abrufintervall"));form.addView(interval,new LinearLayout.LayoutParams(-1,dp(48)));
        TextView backgroundLog=new TextView(this);backgroundLog.setText(AppText.text("Betriebsprotokoll"));backgroundLog.setTextColor(Color.WHITE);backgroundLog.setTextSize(16);backgroundLog.setMinHeight(dp(48));backgroundLog.setGravity(android.view.Gravity.CENTER_VERTICAL);TouchFeedback.apply(backgroundLog);backgroundLog.setOnClickListener(v->BackgroundTrace.show(this));form.addView(backgroundLog);
        settingsAction(form,AppText.text("Diagnosebericht"),7,actions);settingsAction(form,AppText.text("Über die App & Lizenzen"),8,actions);
        ScrollView scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);scroll.addView(form);
        AlertDialog settingsDialog=new AlertDialog.Builder(this).setTitle(AppText.text("Einstellungen")).setView(scroll).setNegativeButton(AppText.text("Schließen"),null).setPositiveButton(AppText.text("Speichern"),null).create();
        int[] actionIds={1,6,2,3,5,4,7,8};
        Runnable availability=()->{
            boolean mutable=!busy&&afterNotifications==null;
            enabled.setEnabled(mutable);interval.setEnabled(mutable);language.setEnabled(mutable);
            if(settingsDialog.isShowing())settingsDialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(mutable);
            for(int i=0;i<actions.size();i++){int id=actionIds[i];boolean allowed=MenuAvailability.allowed(id,busy)&&(!(id==1)||!vehicles.isEmpty())&&(!(id==6)||current!=null);actions.get(i).setEnabled(allowed);actions.get(i).setAlpha(allowed?1f:.45f);}
        };
        settingsBusyUpdate=availability;settingsDialog.setOnDismissListener(dialog->{if(settingsBusyUpdate==availability)settingsBusyUpdate=null;});
        java.util.function.Consumer<Runnable> saveSettings=afterSave->{
            if(busy){activation.setText(AppText.text("Bitte den laufenden Vorgang abwarten."));return;}
            boolean requested=enabled.isChecked();int minutes=interval.getSelectedItemPosition()==2?60:interval.getSelectedItemPosition()==1?30:15;
            settingsDialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
            for(TextView action:actions)action.setEnabled(false);
            Runnable save=()->{
                try{
                    boolean changed=requested!=settings.enabled()||minutes!=settings.minutes();
                    if(!settings.saveSelection(requested,minutes)){
                        activation.setText(AppText.text("Die Hintergrund-Einstellung konnte nicht gespeichert werden. Bitte erneut versuchen."));return;
                    }
                    if(changed)BackgroundTrace.add(this,requested?AppText.text("Hintergrundaufzeichnung vom Benutzer aktiviert."):AppText.text("Hintergrundaufzeichnung vom Benutzer ausgeschaltet."));
                    if(!requested)ChargingMonitor.stop(this);
                    boolean scheduled=BackgroundJobs.restore(this);bindDashboard();
                    if(scheduled){startMinuteMonitorIfCharging();activation.setText(requested?AppText.text("Hintergrundaufzeichnung aktiviert"):AppText.text("Hintergrundaufzeichnung ausgeschaltet"));}
                    else activation.setText(AppText.text("Einstellung gespeichert. Android-Planung fehlgeschlagen; erneuter Versuch beim nächsten App-Start."));
                    if(afterSave!=null)afterSave.run();
                }catch(Exception error){
                    activation.setText(AppText.text("Gespeicherte Hintergrund-Einstellung bleibt erhalten. Der Vorgang konnte nicht abgeschlossen werden; bitte erneut versuchen."));
                    BackgroundTrace.add(this,AppText.text("Fehler beim Anwenden der Hintergrund-Einstellung; gespeicherte Auswahl bleibt erhalten."));
                }finally{
                    if(settingsDialog.isShowing())settingsDialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                    for(TextView action:actions)action.setEnabled(true);
                }
            };
            Runnable denied=()->{enabled.setChecked(settings.enabled());activation.setText(settings.enabled()?AppText.text("Aufzeichnung bleibt aktiviert; Benachrichtigungen nicht freigegeben."):AppText.text("Hintergrundaufzeichnung nicht aktiviert: Benachrichtigungen nicht freigegeben."));if(settingsDialog.isShowing())settingsDialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);for(TextView action:actions)action.setEnabled(true);};
            if(requested&&!settings.enabled()&&!ChargingMonitor.notificationsAllowed(this)){activation.setText(AppText.text("Benachrichtigungsfreigabe wird benötigt …"));notificationAccess(save,denied);}else save.run();
        };
        for(int i=0;i<actions.size();i++){final int id=actionIds[i];actions.get(i).setOnClickListener(v->{settingsDialog.dismiss();accountAction(id);});}
        settingsDialog.setOnShowListener(shown->{settingsDialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->saveSettings.accept(null));availability.run();});
        language.setOnClickListener(v->{
            if(busy){info(AppText.text("Bitte den laufenden Vorgang abwarten."));return;}
            new AlertDialog.Builder(this).setTitle("Sprache / Language").setSingleChoiceItems(new String[]{"Deutsch","English"},AppText.english()?1:0,(dialog,which)->{
                String selected=which==1?"en":"de";
                if(AppText.english()==(which==1)){dialog.dismiss();return;}
                if(!AppLanguage.save(this,selected)){Toast.makeText(this,AppText.text("Die Sprache konnte nicht gespeichert werden."),Toast.LENGTH_LONG).show();return;}
                dialog.dismiss();settingsDialog.dismiss();ChargingMonitor.languageChanged();AuthNotifications.languageChanged(this);recreate();
            }).setNegativeButton(AppText.text("Abbrechen"),null).show();
        });
        settingsDialog.show();
    }
    private void editVehicleName(){
        if(current==null)return;String id=current.id;EditText name=new EditText(this);name.setSingleLine(true);name.setHint(AppText.text("Mein Fahrzeug"));name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(20)});
        name.setText(getSharedPreferences("dashboard",0).getString("name_"+id,""));
        LinearLayout form=new LinearLayout(this);form.setOrientation(LinearLayout.VERTICAL);form.setPadding(dp(20),0,dp(20),0);form.addView(name);
        TextView count=new TextView(this);count.setGravity(android.view.Gravity.END);count.setTextColor(MUTED);count.setText(name.length()+AppText.text(" / 20 Zeichen"));form.addView(count);
        name.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int length,int after){}public void onTextChanged(CharSequence s,int start,int before,int length){count.setText(s.length()+AppText.text(" / 20 Zeichen"));}public void afterTextChanged(android.text.Editable s){}});
        new AlertDialog.Builder(this).setTitle(AppText.text("Fahrzeugname")).setView(form).setNegativeButton(AppText.text("Abbrechen"),null).setPositiveButton(AppText.text("Speichern"),(dialog,which)->{
            getSharedPreferences("dashboard",0).edit().putString("name_"+id,name.getText().toString().trim()).apply();bindDashboard();
        }).show();
    }
    private void checkRemoteSetup(){
        if(remoteChecked||remoteWizard||remoteSetupQueued||busy||current==null)return;remoteChecked=true;
        if(!remoteReady&&!getSharedPreferences("dashboard",0).getBoolean("remote_setup_deferred",false)){
            job(AppText.text("Fernsteuerungs-Einrichtung prüfen …"),()->{
                boolean pending=remoteAuthorization.hasPendingSms();
                return ()->{if(pending)showRemoteForm();else if(!getSharedPreferences("dashboard",0).getBoolean("remote_setup_attempted",false))startRemoteSetup();};
            });
        }
    }
    private void startRemoteSetup(){
        if(busy){remoteSetupQueued=true;Toast.makeText(this,AppText.text("Fernsteuerung wird nach dem laufenden Abruf eingerichtet."),Toast.LENGTH_SHORT).show();return;}
        remoteSetupQueued=false;
        getSharedPreferences("dashboard",0).edit().putBoolean("remote_setup_deferred",false).putBoolean("remote_setup_attempted",true).apply();
        showRemoteForm();
        job(AppText.text("Fernsteuerung vorbereiten …"),()->{
            if(remoteAuthorization.enrolled()){
                remoteAuthorization.credentials();remoteReady=true;
                return ()->{showDashboard();info(AppText.text("Fernsteuerung ist bereits aktiviert."));fetchBattery();};
            }
            if(!remoteAuthorization.hasPendingSms())remoteAuthorization.requestSms();
            return ()->info(AppText.text("Der SMS-Code wurde angefordert. Bitte den empfangenen Code und deine bestehende Fernsteuerungs-PIN eingeben."));
        });
    }
    private void drainRemoteSetup(){if(remoteSetupQueued&&!busy){remoteSetupQueued=false;startRemoteSetup();}}
    private EditText secretInput(String hint,boolean password){
        EditText input=new EditText(this);input.setHint(hint);input.setTextColor(Color.WHITE);input.setHintTextColor(MUTED);input.setSingleLine(true);input.setSaveEnabled(false);
        // Keep the normal numeric keyboard: OEM password keyboards can block Phone Link capture.
        // Mask the PIN independently; do not expose it or save it in view state/autofill.
        input.setInputType(password?InputType.TYPE_CLASS_NUMBER:InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        if(password)input.setTransformationMethod(android.text.method.PasswordTransformationMethod.getInstance());
        input.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING|android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI|android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);content.addView(input);controls.add(input);return input;
    }
    private void showRemoteForm(){
        stopLive();
        dashboard=null;remoteWizard=true;scaffold();
        text(AppText.text("Fernsteuerung aktivieren"),23,Color.WHITE);
        text(AppText.text("Hier richtest du die Fernsteuerung mit einem SMS-Code an deine hinterlegte Handynummer und deiner bestehenden MyOpel-Fernsteuerungs-PIN ein. Der Status der SMS-Anforderung steht oben."),15,MUTED);
        smsInput=secretInput(AppText.text("SMS-Code"),false);pinInput=secretInput(AppText.text("Bestehende Fernsteuerungs-PIN"),true);
        button(AppText.text("Fernsteuerung aktivieren"),true,()->{
            String sms=smsInput.getText().toString().trim(),pin=pinInput.getText().toString();
            if(sms.isEmpty()||!pin.matches("[0-9]{4,8}")){info(AppText.text("Bitte SMS-Code und die bestehende Fernsteuerungs-PIN eingeben."));return;}
            job(AppText.text("Fernsteuerung freigeben …"),()->{remoteAuthorization.activate(sms,pin);remoteReady=true;return ()->{smsInput.setText("");pinInput.setText("");showDashboard();info(AppText.text("Fernsteuerung aktiviert. Du kannst jetzt Aufwecken als ersten Befehl testen."));fetchBattery();};});
        });
        button(AppText.text("Neuen SMS-Code anfordern"),false,()->job(AppText.text("Neuen SMS-Code anfordern …"),()->{remoteAuthorization.requestSms();return ()->info(AppText.text("Ein neuer SMS-Code wurde angefordert."));}));
        button(AppText.text("Später fortsetzen"),false,()->{getSharedPreferences("dashboard",0).edit().putBoolean("remote_setup_deferred",true).apply();showDashboard();info(AppText.text("Die Fahrzeugdaten bleiben verfügbar. Die Fernsteuerung kannst du im Menü einrichten."));});
        text(AppText.text("SMS-Code und PIN werden nicht protokolliert. Die Berechtigungen werden verschlüsselt gespeichert; eine erneute SMS ist im Normalbetrieb nicht erforderlich."),13,MUTED);
    }
    private void startLive(StellantisClient.Vehicle vehicle,JSONObject credentials){
        if(!resumed||dashboard==null||current==null||!current.id.equals(vehicle.id))return;
        String access=credentials.optString("access_token","");if(access.isEmpty())return;
        if(liveConnection!=null&&liveConnection.active()&&vehicle.vin.equals(liveConnection.vehicle)&&access.equals(liveConnection.token))return;
        stopLive();
        liveDiagnosticVehicle=vehicle.id;Diagnostics.live(this,vehicle.id,"connecting");
        long generation=liveGeneration;
        liveConnection=new RemoteEventConnection(vehicle.vin,access,event->runOnUiThread(()->{
            if(isDestroyed()||generation!=liveGeneration||dashboard==null||current==null||!current.id.equals(vehicle.id))return;
            if(vehicleEvents.accept(event,vehicle.vin))try{
                Diagnostics.live(this,vehicle.id,"received");
                ChargeActivity.Observation charge=ChargeActivity.Observation.live(event,System.currentTimeMillis());
                if(charge!=null)IO.execute(()->new ChargeActivityStore(getApplicationContext()).record(vehicle.id,charge));
                JSONObject doors=event.optJSONObject("doors_state");int code=doors==null?-1:doors.optInt("doors_locking_state",-1);
                liveState=code==1||code==3?AppText.text("Verbunden; Verriegelungsmeldung empfangen."):AppText.text("Verbunden; Fahrzeugmeldung ohne eindeutigen Verriegelungswert empfangen.");
                snapshot=vehicleEvents.apply(snapshot);bindDashboard();
            }catch(Exception ignored){}
            else{Diagnostics.live(this,vehicle.id,"unusable");liveState=AppText.text("Verbunden; Fahrzeugmeldung konnte nicht als neuer Status übernommen werden.");dashboard.live(liveState);}
        }),status->runOnUiThread(()->{if(!isDestroyed()&&generation==liveGeneration&&dashboard!=null){liveState=status;dashboard.live(status);Diagnostics.live(this,vehicle.id,AppText.matches(status,"Verbunden; warte auf neue Fahrzeugmeldung.")?"waiting":AppText.matches(status,"Verbunden; Fahrzeugstatus empfangen.")?"received":AppText.matches(status,"Live-Verbindung wird aufgebaut.")?"connecting":"failed");}}));
    }
    private ManualCommandLog manualCommandLog;
    private String liveDiagnosticVehicle="";
    private void stopLive(){if(!liveDiagnosticVehicle.isEmpty()){Diagnostics.live(this,liveDiagnosticVehicle,"paused");liveDiagnosticVehicle="";}liveGeneration++;if(liveConnection!=null){liveConnection.close();liveConnection=null;}liveState="";}
    private void confirmCommand(RemoteCommand command){
        if(busy||current==null)return;
        StellantisClient.Vehicle vehicle=current;VehicleSnapshot state=snapshot;
        new AlertDialog.Builder(this).setTitle(command.confirmation()).setMessage(remoteReady?AppText.text("Soll der Befehl jetzt an dein Fahrzeug gesendet werden?"):AppText.text("Dafür muss zuerst die Fernsteuerung eingerichtet werden. Es wird jetzt noch kein Fahrzeugbefehl gesendet."))
                .setNegativeButton(AppText.text("Abbrechen"),null).setPositiveButton(remoteReady?AppText.text("Senden"):AppText.text("Einrichten"),(dialog,which)->{
                    if(busy)return;
                    if(!remoteReady){startRemoteSetup();return;}
                    try{command.parameters(state);}catch(Exception error){new AlertDialog.Builder(this).setTitle(AppText.text("Befehl nicht gesendet")).setMessage(safeMessage(error)).setPositiveButton("OK",null).show();return;}
                    Diagnostics.commandStart(this,vehicle.id,command);
                    ManualCommandLog operationLog=new ManualCommandLog(command,text->BackgroundTrace.add(MainActivity.this,text));
                    manualCommandLog=operationLog;operationLog.start();
                    commandInFlight=command.label();
                    updateCommandStatus(command.label()+AppText.text(": wird vorbereitet …"));
                    setBusy(true);
                    commandRunner=new RemoteCommandRunner(command,state,IO,(delay,action)->polling.postDelayed(action,delay),new RemoteCommandRunner.Operations(){
                        public VehicleSnapshot readState(long started) throws Exception {
                            VehicleSnapshot observed=snapshot;
                            if(RemoteCommandState.reached(command,observed,started,System.currentTimeMillis()))return observed;
                            VehicleSnapshot fresh=Diagnostics.fetch(MainActivity.this,client,vehicle,"command_check");
                            try{history.record(vehicle.id,fresh);}catch(Exception ignored){}
                            runOnUiThread(()->{if(!isDestroyed()&&dashboard!=null&&current!=null&&vehicle.id.equals(current.id)){
                                try{snapshot=LastVehicleStore.merge(snapshot,vehicleEvents.apply(fresh));}catch(Exception ignored){snapshot=fresh;}
                                bindDashboard();dashboard.connection(true);
                            }});
                            return fresh;
                        }
                        public RemoteMqtt.Result send(VehicleSnapshot value,java.util.function.Consumer<String> progress) throws Exception {
                            Diagnostics.commandSending(MainActivity.this,vehicle.id);operationLog.sending();
                            try{
                                JSONObject credentials=remoteAuthorization.credentials();
                                RemoteMqtt.Result result=new RemoteMqtt(MainActivity.this,operationLog.attempt(),false).send(credentials,vehicle,command,value,text->{operationLog.progress(text);progress.accept(text);},()->!isDestroyed()&&commandRunner!=null&&commandRunner.allowed());
                                Diagnostics.commandReply(MainActivity.this,vehicle.id,result);operationLog.reply(result);return result;
                            }catch(Exception error){Diagnostics.commandError(MainActivity.this,vehicle.id);operationLog.error();throw error;}
                        }
                    },status->runOnUiThread(()->{if(!isDestroyed())updateCommandStatus(status);}),result->runOnUiThread(()->{
                        if(isDestroyed())return;
                        Diagnostics.commandFinished(this,vehicle.id,result.completed);operationLog.finish(result.completed);manualCommandLog=null;
                        commandRunner=null;commandInFlight="";setBusy(false);updateCommandStatus(result.message);
                        if(result.completed&&command==RemoteCommand.CHARGE_START&&resumed&&new BackgroundSettings(this).enabled())ChargingMonitor.start(this);
                        if(result.completed)polling.postDelayed(()->{if(dashboard!=null&&!busy&&!isDestroyed())fetchBattery();},10000);
                        else if(resumed)new AlertDialog.Builder(this).setTitle(AppText.text("Befehlsrückmeldung")).setMessage(result.message).setPositiveButton("OK",null).show();
                        drainBrowserCallback();drainRemoteSetup();drainLoginNotice();
                    }),System::currentTimeMillis);
                    commandRunner.start();
                }).show();
    }
    private void updateCommandStatus(String status){lastCommand=status;if(dashboard!=null){dashboard.remote(remoteReady,status);dashboard.remotePending(!commandInFlight.isEmpty());}info(status);}
    private static String chargingLabel(String state) {
        switch (state) {
            case "InProgress": return AppText.text("Wird geladen");
            case "Stopped": return AppText.text("Gestoppt");
            case "Finished": return AppText.text("Abgeschlossen");
            case "Disconnected": return AppText.text("Nicht angeschlossen");
            case "Failure": return AppText.text("Ladefehler");
            default: return state.isEmpty() ? AppText.text("Nicht verfügbar") : state;
        }
    }
    private static String date(String value) {
        if (value.isEmpty()) return AppText.text("Zeitpunkt nicht verfügbar");
        try { return OffsetDateTime.parse(value).atZoneSameInstant(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern(AppText.datePattern()+" HH:mm:ss",AppText.locale())); }
        catch (Exception e) { return AppText.text("Zeitpunkt nicht verfügbar"); }
    }
    private ArrayAdapter<String> adapter(List<String> entries) {
        ArrayAdapter<String> result = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, entries);
        result.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        return result;
    }
    private interface Task { Runnable run() throws Exception; }
    private void job(String label, Task task) {job(label,false,task);}
    private void job(String label,boolean fetchingData,Task task){job(label,fetchingData,IO,task);}
    private void job(String label,boolean fetchingData,ExecutorService executor,Task task) {
        if (busy) return;
        dataFetchInFlight=fetchingData;
        setBusy(true); info(label);
        executor.execute(() -> {
            try {
                Runnable complete = task.run();
                runOnUiThread(() -> { if (isDestroyed()) return; setBusy(false); complete.run(); drainBrowserCallback(); drainRemoteSetup(); drainLoginNotice(); });
            } catch (Exception e) {
                String safe = label.replace(" …","")+": "+safeMessage(e);
                boolean[] sessionExists = {true};
                try { sessionExists[0] = client.hasSession(); } catch (Exception ignored) {}
                runOnUiThread(() -> {
                    if (isDestroyed()) return;
                    setBusy(false);
                    if (!sessionExists[0]) showLogin();else if(starting)startupFailure(safe);
                    info(safe);
                    if(!commandInFlight.isEmpty()){
                        commandInFlight="";updateCommandStatus(safe);
                        new AlertDialog.Builder(this).setTitle(AppText.text("Fernbefehl fehlgeschlagen")).setMessage(safe).setPositiveButton("OK",null).show();
                    }
                    if(remoteWizard&&sessionExists[0])new AlertDialog.Builder(this).setTitle(AppText.text("Fernsteuerung: Anfrage fehlgeschlagen")).setMessage(safe).setPositiveButton("OK",null).show();
                    drainBrowserCallback();
                    drainRemoteSetup();drainLoginNotice();
                });
            }
        });
    }
    private static String safeMessage(Exception e) {
        if (e instanceof StellantisClient.ApiException || e instanceof IllegalArgumentException) return e.getMessage();
        if (e instanceof java.io.IOException) return ConnectionFailure.describe(e);
        if (e instanceof java.security.GeneralSecurityException) return AppText.text("Die gespeicherte Anmeldung konnte nicht entschlüsselt werden.");
        if (e instanceof org.json.JSONException) return AppText.text("Unerwartetes Antwortformat vom Fahrzeughersteller. Bitte später erneut versuchen.");
        // Internal errors may contain tokens or URLs; never display raw exception strings.
        return AppText.text("Die Anfrage konnte nicht abgeschlossen werden. Bitte erneut versuchen.");
    }
    private void setBusy(boolean value) {
        busy = value;if(!value)dataFetchInFlight=false;
        if (dashboard != null) dashboard.busy(value,dataFetchInFlight);
        else progress.setVisibility(value ? View.VISIBLE : View.INVISIBLE);
        for (View view : controls) view.setEnabled(!value);
        if(settingsBusyUpdate!=null)settingsBusyUpdate.run();
    }
    private void info(String value) { if (dashboard != null) dashboard.info(value+(vehicleListWarning.isEmpty()?"":"\n"+vehicleListWarning)); else if (message != null) message.setText(value); }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    @Override protected void onResume() {super.onResume();allowScreenCapture();BackgroundJobs.restore(this);ChargingMonitor.resumeSaved(this);resumed=true;AppRuntime.visible=true;if(pendingPermissionOutcome!=null){Runnable outcome=pendingPermissionOutcome;pendingPermissionOutcome=null;new Handler(Looper.getMainLooper()).post(outcome);}polling.removeCallbacks(refreshTick);polling.postDelayed(refreshTick,60000);if(dashboard!=null&&current!=null&&!busy)fetchBattery();}
    @Override protected void onDestroy(){if(commandRunner!=null){commandRunner.cancel();if(manualCommandLog!=null)manualCommandLog.cancel();if(current!=null)Diagnostics.commandInterrupted(this,current.id);}if(updater!=null)updater.close();super.onDestroy();}
    @Override protected void onPause() {releaseInput();resumed=false;AppRuntime.visible=false;polling.removeCallbacks(refreshTick);try{stopLive();}finally{super.onPause();}}
}
