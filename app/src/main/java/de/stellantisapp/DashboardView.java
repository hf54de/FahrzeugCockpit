package de.stellantisapp;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Native rendering of the user's three dark Home Assistant cards. */
final class DashboardView extends LinearLayout {
    static final int BG=0xff151719, CARD=0xff202224, BORDER=0xff2d3033, TEXT=0xfff1f3f5, MUTED=0xffa9b1bc, YELLOW=0xffffd500;
    interface Listener {
        void refresh(); void account(View anchor); void day(LocalDate date); void chooseDay(LocalDate date);
        default void chooseRange(HistoryRange range){chooseDay(range.from);}
        default void showHistoryRange(HistoryRange range){day(range.from);}
        default void clearHistory(){}
        void openMap(double latitude,double longitude);
        default void command(RemoteCommand command){}
        default void limit(int delta){} default void automatic(boolean enabled){} default void settings(){} default void monitor(){}
    }
    private final Listener listener;
    private final boolean network;
    private final FrameLayout page;
    private final ProgressBar progress;
    private final View account;
    private final TextView vehicleTitle,commandCount;
    private final View headerStatusHelp;
    private android.app.AlertDialog headerHelpDialog;
    private final StatusLamp connectionLamp,remoteLamp;
    private Boolean connected;
    private TextView chargeHeading,chargeSummary;
    private View manufacturerWarning,commandWarning;
    private TextView manufacturerWarningText,commandWarningText;
    private final android.content.SharedPreferences manufacturerPreferences,chargePreferences,commandPreferences;
    private final android.content.SharedPreferences.OnSharedPreferenceChangeListener commandListener=(prefs,key)->{if(key==null||"command_counts".equals(key))post(this::updateCommandCount);};
    private final Runnable commandCountTick=this::refreshCommandCount;
    private final android.content.SharedPreferences.OnSharedPreferenceChangeListener chargeListener=(prefs,key)->post(this::updateChargeSummary);
    private final android.content.SharedPreferences.OnSharedPreferenceChangeListener manufacturerListener=(prefs,key)->{if("warning_status".equals(key))post(this::updateLamps);};
    private String vehicleName="";
    private final List<View> commands=new ArrayList<>();
    private boolean remoteReady,working,remotePending,dataPending;
    private String commandStatus=AppText.text("Noch kein Befehl");
    private int scrollPosition;
    private ScrollView scroll;
    private TextView message;
    private String liveState="";
    private String info="",vehicleId="";
    private VehicleSnapshot data;
    private Bitmap picture;
    private ImageView imageView;
    private View imageFallback;
    private LocalDate selectedDay=LocalDate.now();
    private HistoryRange selectedRange=HistoryRange.day(LocalDate.now());
    private List<BatteryHistory.Point> history=new ArrayList<>();

    DashboardView(Context context,Listener listener,boolean network) {
        super(context);this.listener=listener;this.network=network;
        manufacturerPreferences=context.getSharedPreferences("manufacturer_requests",Context.MODE_PRIVATE);
        chargePreferences=context.getSharedPreferences(ChargeActivityStore.PREFERENCES,Context.MODE_PRIVATE);
        commandPreferences=new BackgroundSettings(context).prefs;
        setOrientation(VERTICAL);setBackgroundColor(BG);
        FrameLayout bar=new FrameLayout(context);
        TextView title=label(AppText.text("Mein Fahrzeug"),18,TEXT);vehicleTitle=title;title.setSingleLine(true);title.setEllipsize(android.text.TextUtils.TruncateAt.END);title.setTypeface(null,Typeface.BOLD);title.setGravity(Gravity.CENTER);title.setPadding(dp(112),0,dp(112),0);bar.addView(title,new FrameLayout.LayoutParams(-1,dp(48)));
        HeaderIndicators indicators=new HeaderIndicators(context);headerStatusHelp=indicators;indicators.setGravity(Gravity.CENTER);indicators.setPadding(dp(24),0,0,0);indicators.setTag("header_status_help");
        indicators.setOnClickListener(v->showHeaderHelp());TouchFeedback.apply(indicators);
        connectionLamp=new StatusLamp(context);remoteLamp=new StatusLamp(context);
        connectionLamp.setTag("connection_status_led");remoteLamp.setTag("remote_status_led");vehicleTitle.setTag("vehicle_header_title");
        indicators.addView(connectionLamp,new LayoutParams(0,dp(48),1));indicators.addView(remoteLamp,new LayoutParams(0,dp(48),1));
        commandCount=label("0",14,TEXT);commandCount.setTag("daily_command_count");commandCount.setGravity(Gravity.CENTER);commandCount.setMaxLines(1);commandCount.setHorizontallyScrolling(false);commandCount.setAutoSizeTextTypeUniformWithConfiguration(10,14,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        commandCount.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        indicators.addView(commandCount,new LayoutParams(0,dp(48),1));updateCommandCount();
        bar.addView(indicators,new FrameLayout.LayoutParams(dp(112),dp(48),Gravity.START));
        LinearLayout actions=new LinearLayout(context);bar.addView(actions,new FrameLayout.LayoutParams(dp(40),dp(48),Gravity.END));
        TextView more=label("⋮",26,MUTED);more.setGravity(Gravity.CENTER);more.setContentDescription(AppText.text("Einstellungen, Updates und Hilfe"));account=more;more.setTag("account_menu");
        actions.addView(more,new LayoutParams(dp(40),dp(48)));more.setOnClickListener(v->listener.account(v));addView(bar,new LayoutParams(-1,dp(48)));
        TouchFeedback.apply(more);
        progress=new ProgressBar(context,null,android.R.attr.progressBarStyleHorizontal);progress.setIndeterminate(true);
        progress.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(YELLOW));progress.setVisibility(INVISIBLE);addView(progress,new LayoutParams(-1,dp(2)));
        page=new FrameLayout(context);addView(page,new LayoutParams(-1,0,1));render();
    }
    @Override protected void onAttachedToWindow(){super.onAttachedToWindow();manufacturerPreferences.registerOnSharedPreferenceChangeListener(manufacturerListener);chargePreferences.registerOnSharedPreferenceChangeListener(chargeListener);commandPreferences.registerOnSharedPreferenceChangeListener(commandListener);updateLamps();updateChargeSummary();refreshCommandCount();}
    @Override protected void onDetachedFromWindow(){manufacturerPreferences.unregisterOnSharedPreferenceChangeListener(manufacturerListener);chargePreferences.unregisterOnSharedPreferenceChangeListener(chargeListener);commandPreferences.unregisterOnSharedPreferenceChangeListener(commandListener);removeCallbacks(commandCountTick);if(headerHelpDialog!=null)headerHelpDialog.dismiss();super.onDetachedFromWindow();}
    private void updateCommandCount(){
        if(commandCount==null)return;int count=new CommandJournal(getContext()).today();commandCount.setText(Integer.toString(count));
        String description=DiagnosticData.text("Heute gesendete Fahrzeugbefehle: ","Vehicle commands transmitted today: ")+count;commandCount.setContentDescription(description);updateHeaderHelpDescription();
        if(commandWarning!=null){String warning=CommandJournal.dailyWarning(count);commandWarningText.setText(warning);commandWarning.setVisibility(warning.isEmpty()?GONE:VISIBLE);}
    }
    private void refreshCommandCount(){
        removeCallbacks(commandCountTick);updateCommandCount();if(!isAttachedToWindow()||getWindowVisibility()!=VISIBLE)return;
        java.time.ZonedDateTime now=java.time.ZonedDateTime.now();long midnight=Duration.between(now,now.toLocalDate().plusDays(1).atStartOfDay(now.getZone())).toMillis()+50;
        // Refresh local counts on clock/date changes as well; this never contacts the vehicle.
        postDelayed(commandCountTick,Math.max(50,Math.min(60000,midnight)));
    }
    @Override protected void onWindowVisibilityChanged(int visibility){super.onWindowVisibilityChanged(visibility);if(commandCount!=null){if(visibility==VISIBLE)refreshCommandCount();else removeCallbacks(commandCountTick);}}
    void bind(String id,VehicleSnapshot snapshot,Bitmap bitmap,LocalDate day,List<BatteryHistory.Point> points){bind(id,snapshot,bitmap,HistoryRange.day(day),points);}
    void bind(String id,VehicleSnapshot snapshot,Bitmap bitmap,HistoryRange range,List<BatteryHistory.Point> points) {
        if(!vehicleId.equals(id)){scrollPosition=0;connected=null;}
        else rememberScroll();
        if(vehicleId.equals(id)&&data==snapshot&&selectedRange.equals(range)&&history==points){picture(bitmap);return;}
        vehicleId=id;data=snapshot;picture=bitmap;selectedRange=range;selectedDay=range.from;history=points;render();
    }
    void picture(Bitmap bitmap) {
        picture=bitmap;
        if(imageView!=null){imageView.setImageBitmap(bitmap);imageView.setVisibility(bitmap==null?GONE:VISIBLE);if(imageFallback!=null)imageFallback.setVisibility(bitmap==null?VISIBLE:GONE);}
    }
    private void dailyCommandWarning(LinearLayout body){
        LinearLayout banner=new LinearLayout(getContext());banner.setGravity(Gravity.CENTER);banner.setPadding(dp(12),dp(6),dp(12),dp(6));banner.setTag("daily_command_warning");
        TextView triangle=label("\u26a0\ufe0e",20,0xffef5350);triangle.setGravity(Gravity.CENTER);banner.addView(triangle,new LayoutParams(dp(28),-2));
        commandWarningText=label("",12,TEXT);commandWarningText.setGravity(Gravity.CENTER);banner.addView(commandWarningText,new LayoutParams(-2,-2));
        commandWarning=banner;body.addView(banner,new LayoutParams(-1,-2));updateCommandCount();
    }
    private View warningBanner(LinearLayout body){
        LinearLayout banner=new LinearLayout(getContext());banner.setGravity(Gravity.CENTER_VERTICAL);banner.setTag("manufacturer_warning");
        TextView triangle=label("\u26a0\ufe0e",22,0xffef5350);triangle.setGravity(Gravity.CENTER);banner.addView(triangle,new LayoutParams(dp(32),-2));
        TextView text=label(new RequestBackoff(getContext()).warningText(),12,TEXT);manufacturerWarningText=text;banner.addView(text,new LayoutParams(0,-2,1));
        TextView information=label("ⓘ",22,MUTED);information.setGravity(Gravity.CENTER);information.setContentDescription(DiagnosticData.text("Weitere Informationen zur Herstellerverbindung","More information about the manufacturer connection"));banner.addView(information,new LayoutParams(dp(48),dp(48)));TouchFeedback.apply(information);information.setOnClickListener(v->manufacturerExplanation());
        body.addView(banner,new LayoutParams(-1,-2));return banner;
    }
    private void manufacturerExplanation(){
        if(new RequestBackoff(getContext()).warningStatus()==RequestBackoff.TIMEOUT){
            new android.app.AlertDialog.Builder(getContext()).setTitle(DiagnosticData.text("Zeitüberschreitung","Request timeout"))
                .setMessage(DiagnosticData.text("Der Hersteller hat nicht rechtzeitig geantwortet. Ursache können eine Serverstörung oder Verbindungsprobleme sein; dies ist kein Nachweis einer Zugriffssperre.\n\nDeine Anmeldung bleibt gespeichert. Die Hintergrundaufzeichnung bleibt eingeschaltet, wenn du sie aktiviert hast. Die App versucht den Abruf später erneut; gespeicherte Fahrzeugwerte bleiben mit ihrem Datenstand sichtbar.\n\nDer Hinweis verschwindet nach dem nächsten erfolgreichen Fahrzeugdatenabruf.","The manufacturer did not respond in time. A server outage or connection problems may be the cause; this does not prove an access restriction.\n\nYour sign-in remains saved. Background recording stays enabled if you enabled it. The app retries later; saved vehicle readings remain visible with their data timestamp.\n\nThis warning disappears after the next successful vehicle data fetch."))
                .setPositiveButton("OK",null).show();return;
        }
        new android.app.AlertDialog.Builder(getContext()).setTitle(DiagnosticData.text("Herstellerverbindung","Manufacturer connection"))
            .setMessage(DiagnosticData.text("Der Herstellerzugang ist vorübergehend gestört oder begrenzt. HTTP 500/503 kann auch auf eine allgemeine Serverstörung hinweisen; eine Sperre wegen zu vieler Anfragen ist damit nicht bewiesen.\n\nOpel empfiehlt zum Schutz der Fahrzeugkomponenten und der 12V-Batterie durchschnittlich höchstens 15 Fahrzeuganweisungen pro Tag. Das ist keine bestätigte feste Abrufgrenze. Datenabrufe und Fahrzeugbefehle werden im Protokoll unterschieden.\n\nDie Hintergrundaufzeichnung bleibt eingeschaltet und versucht Abrufe später erneut. Gespeicherte Werte bleiben sichtbar. Der Hinweis verschwindet nach einem erfolgreichen Fahrzeugdatenabruf.","Manufacturer access is temporarily unavailable or restricted. HTTP 500/503 may also indicate a general server outage; it does not prove a restriction due to excessive requests.\n\nTo protect vehicle components and the 12V battery, Opel recommends an average of no more than 15 vehicle instructions per day. This is not a confirmed fixed data-fetch limit. The log distinguishes data fetches from vehicle commands.\n\nBackground recording stays enabled and retries later. Saved readings remain visible. This warning disappears after vehicle data is successfully fetched."))
            .setPositiveButton("OK",null).show();
    }
    private boolean connectionConfirmed(){return data!=null&&data.receivedAt>0&&!data.raw.optBoolean("_appCached")&&!Boolean.FALSE.equals(connected);}
    void connection(boolean value){boolean previous=connectionConfirmed();connected=value;updateLamps();if(previous!=connectionConfirmed()){rememberScroll();render();}}
    private String connectionHint(){if(new RequestBackoff(getContext()).warning())return new RequestBackoff(getContext()).warningText();return connectionConfirmed()?AppText.text("Datenverbindung: verbunden. Der letzte Fahrzeugabruf war erfolgreich."):AppText.text("Datenverbindung: noch nicht bestätigt oder letzter Abruf fehlgeschlagen.");}
    private String remoteHint(){if(remotePending)return AppText.text("Fernsteuerung: Befehl läuft. Warte auf Bestätigung; die grüne LED blinkt auch während geplanter Wiederholungen.");if(dataPending)return AppText.english()?"Vehicle data is being fetched. The right LED flashes with the activity indicator.":"Fahrzeugdaten werden abgerufen. Die rechte LED blinkt gleichzeitig mit der Aktivitätsanzeige.";return remoteReady?AppText.text("Fernsteuerung aktiv: Die Freigabe ist eingerichtet. Die Ausführung eines Befehls muss weiterhin vom Fahrzeug bestätigt werden."):AppText.text("Fernsteuerung: nicht eingerichtet.");}
    private void updateLamps(){boolean warning=new RequestBackoff(getContext()).warning();if(manufacturerWarning!=null)manufacturerWarning.setVisibility(warning?VISIBLE:GONE);if(manufacturerWarningText!=null)manufacturerWarningText.setText(new RequestBackoff(getContext()).warningText());boolean active=working&&(dataPending||remotePending);connectionLamp.state(connectionConfirmed()&&!warning,connectionHint(),warning);connectionLamp.blink(false);remoteLamp.state(remoteReady||active,remoteHint());remoteLamp.blink(active);updateHeaderHelpDescription();}
    private void updateHeaderHelpDescription(){
        if(headerStatusHelp!=null)headerStatusHelp.setContentDescription(DiagnosticData.text("Statusanzeigen. ","Status indicators. ")+connectionHint()+" "+remoteHint()+" "+(commandCount==null?"":commandCount.getContentDescription())+DiagnosticData.text(" Antippen für Erklärung."," Tap for an explanation."));
    }
    private void showHeaderHelp(){
        if(headerHelpDialog!=null&&headerHelpDialog.isShowing())return;
        headerHelpDialog=new android.app.AlertDialog.Builder(getContext()).setTitle(DiagnosticData.text("Statusanzeigen","Status indicators"))
            .setMessage(DiagnosticData.text("Linke LED: Status des Fahrzeugdatenabrufs.\n\nRechte LED: Freischaltung der Fernsteuerung; blinkt während Datenabrufen und Fernbefehlen.\n\nZahl: Heute von dieser App gesendete Fahrzeugbefehle, einschließlich Wiederholungen.","Left LED: Status of vehicle data retrieval.\n\nRight LED: Remote-control authorization; flashes during data fetches and remote commands.\n\nNumber: Vehicle commands sent by this app today, including retries."))
            .setPositiveButton("OK",null).create();
        headerHelpDialog.setOnDismissListener(dialog->headerHelpDialog=null);headerHelpDialog.show();
    }
    void info(String value){info=value;updateInfo();updateLamps();}
    void live(String value){liveState=value;updateInfo();}
    private void updateInfo(){if(message!=null)message.setText(infoText());}
    private String infoText(){return DashboardInfo.text(data,remoteReady,liveState,info);}
    private String lockHintText(){return AppText.text("Verriegelungsstatus: nicht verfügbar – ")+(remoteReady?(liveState.isEmpty()?AppText.text("Live-Status wird abgerufen."):liveState):AppText.text("Fernsteuerung für den Live-Status einrichten."));}
    void vehicleName(String value){vehicleName=value==null?"":value.trim();vehicleTitle.setText(vehicleName.isEmpty()?AppText.text("Mein Fahrzeug"):vehicleName);if(chargeHeading!=null)chargeHeading.setText(chargeHeadingText());}
    private String chargeHeadingText(){return AppText.text("Ladestand · ")+format(data==null?null:data.level,0," %");}
    private void rememberScroll(){if(scroll!=null&&scroll.isLaidOut())scrollPosition=scroll.getScrollY();}
    void remote(boolean ready,String status){if(remoteReady!=ready||!commandStatus.equals(status)){rememberScroll();remoteReady=ready;commandStatus=status;render();}updateLamps();}
    void remotePending(boolean value){remotePending=value;updateLamps();}
    void busy(boolean value){busy(value,false);}
    void busy(boolean value,boolean fetchingData){working=value;dataPending=value&&fetchingData;progress.setIndeterminate(true);progress.setVisibility(value?VISIBLE:INVISIBLE);account.setEnabled(true);updateLamps();if(scroll instanceof RefreshScrollView)((RefreshScrollView)scroll).refreshing(value);for(View command:commands)command.setEnabled(!value);}
    private void render() {
        updateLamps();
        page.removeAllViews();imageView=null;imageFallback=null;chargeHeading=null;commands.clear();
        scroll=new RefreshScrollView(getContext(),new RefreshScrollView.Listener(){
            public void pulling(float fraction){if(!working){progress.setIndeterminate(false);progress.setProgress((int)(100*fraction));progress.setVisibility(VISIBLE);}}
            public void refresh(){progress.setIndeterminate(true);listener.refresh();if(!working)progress.setVisibility(INVISIBLE);}
            public void cancelled(){if(!working)progress.setVisibility(INVISIBLE);}
        });((RefreshScrollView)scroll).refreshing(working);scroll.setFillViewport(false);scroll.setClipToPadding(false);
        LinearLayout body=column();body.setPadding(dp(8),dp(8),dp(8),dp(18));scroll.addView(body);page.addView(scroll);
        overview(body);history(body);location(body);status(body);
        LinearLayout information=card(body);message=label(infoText(),11,MUTED);message.setGravity(Gravity.CENTER);message.setPadding(dp(12),dp(9),dp(12),dp(9));information.addView(message);
        ((RefreshScrollView)scroll).restorePosition(scrollPosition);
    }
    private void overview(LinearLayout body) {
        LinearLayout battery=card(body);battery.setPadding(dp(18),dp(16),dp(18),dp(16));
        TextView heading=label(chargeHeadingText(),19,TEXT);chargeHeading=heading;heading.setGravity(Gravity.CENTER);heading.setMaxLines(2);heading.setEllipsize(android.text.TextUtils.TruncateAt.END);
        battery.addView(heading);BatteryGauge gauge=new BatteryGauge(getContext(),data==null?null:data.level);
        LayoutParams gaugeParams=new LayoutParams(-1,dp(24));gaugeParams.topMargin=dp(10);battery.addView(gauge,gaugeParams);
        dailyCommandWarning(body);manufacturerWarning=warningBanner(body);updateLamps();
        LinearLayout indicators=row(body);
        tile(indicators,"plug",data==null||data.plugged==null?AppText.text("Nicht verfügbar"):data.plugged?AppText.text("Eingesteckt"):AppText.text("Ausgesteckt"),data!=null&&Boolean.TRUE.equals(data.plugged),false);
        tile(indicators,"battery",data==null?AppText.text("Nicht verfügbar"):charging(data.charging),data!=null&&"InProgress".equals(data.charging),false);
        tile(indicators,"heart",data==null||data.soh==null?AppText.text("SOH nicht verfügbar"):"SOH "+format(data.soh,0," %"),false,false);
        LinearLayout car=card(body);FrameLayout image=new FrameLayout(getContext());
        imageView=new ImageView(getContext());imageView.setScaleType(ImageView.ScaleType.FIT_CENTER);imageView.setScaleX(.95f);imageView.setScaleY(.95f);imageView.setPadding(dp(18),dp(16),dp(18),dp(4));imageView.setContentDescription(AppText.text("Fahrzeugbild vom Fahrzeughersteller"));
        image.addView(imageView,new FrameLayout.LayoutParams(-1,dp(190),Gravity.CENTER));
        LinearLayout fallback=column();fallback.setGravity(Gravity.CENTER);
        DashboardIcon carIcon=new DashboardIcon(getContext(),"car",0xff69717b);fallback.addView(carIcon,new LayoutParams(dp(100),dp(78)));
        TextView placeholder=label(AppText.text("Fahrzeugbild"),12,MUTED);placeholder.setGravity(Gravity.CENTER);fallback.addView(placeholder);image.addView(fallback,new FrameLayout.LayoutParams(-1,-1));imageFallback=fallback;
        car.addView(image,new LayoutParams(-1,dp(220)));picture(picture);
        LinearLayout metrics=new LinearLayout(getContext());metrics.setPadding(dp(5),0,dp(5),dp(13));
        metric(metrics,AppText.text("Außentemperatur"),format(data==null?null:data.temperature,1," °C"));
        metric(metrics,AppText.text("Km-Stand"),format(data==null?null:data.mileage,2," km"));
        metric(metrics,AppText.text("Letzte Fahrt"),format(data==null?null:data.trip,2," km"));
        metric(metrics,AppText.text("Reichweite"),format(data==null?null:data.range,2," km"));car.addView(metrics);
        LinearLayout first=row(body);boolean receivedData=connectionConfirmed();tile(first,"connected",receivedData?AppText.text("Verbunden"):AppText.text("Verbindung wird geprüft"),receivedData,false);
        tile(first,"wake",AppText.text("Aufwecken"),false,true);tile(first,"charge",AppText.text("Laden Start"),data!=null&&"InProgress".equals(data.charging),true);tile(first,"stop",AppText.text("Laden Stopp"),data!=null&&!data.charging.isEmpty()&&!"InProgress".equals(data.charging),true);
        LinearLayout second=row(body);tile(second,"fan",AppText.text("Klima Start"),data!=null&&Boolean.TRUE.equals(data.conditioning),true);tile(second,"fanoff",AppText.text("Klima Stopp"),data!=null&&Boolean.FALSE.equals(data.conditioning),true);
        tile(second,"unlock",AppText.text("Öffnen"),data!=null&&"Unlocked".equals(data.locks),true);tile(second,"lock",AppText.english()?"Lock":"Schließen",data!=null&&("Locked".equals(data.locks)||"SuperLocked".equals(data.locks)),true);
        LinearLayout actions=row(body);tile(actions,"horn",AppText.text("Hupe hupen"),false,true);tile(actions,"light",AppText.text("Finder-Licht (Blinken)"),false,true);
        LinearLayout details=card(body);title(details,AppText.text("Lade-Details"));
        Switch limitSwitch=new Switch(getContext());limitSwitch.setText(AppText.text("80-%-Ladegrenze"));limitSwitch.setTextColor(TEXT);limitSwitch.setTextSize(14);limitSwitch.setPadding(dp(18),dp(12),dp(18),dp(12));limitSwitch.setChecked(data!=null&&Boolean.TRUE.equals(data.chargeLimit80));
        limitSwitch.setThumbTintList(new android.content.res.ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{YELLOW,MUTED}));
        limitSwitch.setTrackTintList(new android.content.res.ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{0x77ffd500,0xff555b63}));
        limitSwitch.setEnabled(!working);limitSwitch.setContentDescription(AppText.text("80-Prozent-Ladegrenze im Fahrzeug"));commands.add(limitSwitch);details.addView(limitSwitch,new LayoutParams(-1,-2));
        TextView limitState=label(AppText.text("Im Fahrzeug: ")+(data==null||data.chargeLimit80==null?AppText.text("Status noch nicht verfügbar"):data.chargeLimit80?AppText.text("aktiviert"):AppText.text("ausgeschaltet")),11,MUTED);limitState.setPadding(dp(18),0,dp(18),dp(12));details.addView(limitState);
        limitSwitch.setOnClickListener(v->{boolean enable=limitSwitch.isChecked();Boolean known=data==null?null:data.chargeLimit80;limitSwitch.setChecked(Boolean.TRUE.equals(known));
            if(known==null)new android.app.AlertDialog.Builder(getContext()).setTitle(AppText.text("80-%-Ladegrenze")).setItems(new String[]{AppText.text("Aktivieren"),AppText.text("Deaktivieren")},(dialog,index)->listener.command(index==0?RemoteCommand.LIMIT80_ON:RemoteCommand.LIMIT80_OFF)).setNegativeButton(AppText.text("Abbrechen"),null).show();
            else listener.command(enable?RemoteCommand.LIMIT80_ON:RemoteCommand.LIMIT80_OFF);
        });
        BackgroundSettings options=new BackgroundSettings(getContext());
        LinearLayout target=new LinearLayout(getContext());target.setGravity(Gravity.CENTER_VERTICAL);target.setPadding(dp(18),dp(8),dp(10),dp(8));
        TextView targetName=label(AppText.text("Variables Ladelimit"),13,MUTED);target.addView(targetName,new LayoutParams(0,-2,1));
        TextView minus=label("−",24,TEXT),value=label(options.limit(vehicleId)+" %",14,TEXT),plus=label("+",24,TEXT);minus.setGravity(Gravity.CENTER);plus.setGravity(Gravity.CENTER);value.setGravity(Gravity.CENTER);
        target.addView(minus,new LayoutParams(dp(42),dp(48)));target.addView(value,new LayoutParams(dp(55),dp(48)));target.addView(plus,new LayoutParams(dp(42),dp(48)));details.addView(target);
        minus.setContentDescription(AppText.text("Ladelimit um ein Prozent verringern"));plus.setContentDescription(AppText.text("Ladelimit um ein Prozent erhöhen"));minus.setOnClickListener(v->listener.limit(-1));plus.setOnClickListener(v->listener.limit(1));TouchFeedback.apply(minus);TouchFeedback.apply(plus);commands.add(minus);commands.add(plus);
        Switch automatic=new Switch(getContext());automatic.setText(AppText.text("Automatischer Ladestopp"));automatic.setTextColor(TEXT);automatic.setTextSize(14);automatic.setPadding(dp(18),0,dp(18),dp(10));automatic.setChecked(options.automatic(vehicleId));automatic.setEnabled(!working);details.addView(automatic);commands.add(automatic);
        automatic.setOnClickListener(v->{boolean requested=automatic.isChecked();automatic.setChecked(options.automatic(vehicleId));listener.automatic(requested);});
        String automaticStatus=options.status(vehicleId);String monitoring=ChargingMonitor.active?AppText.text("Minutenüberwachung läuft."):AppText.text("Minutenüberwachung läuft nicht.");
        TextView autoHint=label((options.automatic(vehicleId)?AppText.text("Automatik aktiviert. "):AppText.text("Automatik ausgeschaltet. "))+monitoring+(automaticStatus.isEmpty()?"":"\n"+automaticStatus),11,MUTED);autoHint.setPadding(dp(18),0,dp(18),dp(8));details.addView(autoHint);
        detail(details,"clock",AppText.text("Voraussichtlich fertig"),finish(data),false);
        detail(details,"bolt",AppText.text("Laderate"),format(data==null?null:data.chargingRate,2," km/h"),false);
        detail(details,"plug",AppText.text("Ladetyp"),chargeType(data==null?"":data.chargingMode),false);
        detail(details,"starter",AppText.text("12V Starterbatterie"),format(data==null?null:data.serviceBattery,1," %"),data!=null&&data.serviceBattery!=null&&data.serviceBattery<70);
        detail(details,"chat",AppText.text("Letzter Befehlsstatus"),commandStatus,false);
    }
    private void updateChargeSummary(){if(chargeSummary==null)return;String text=new ChargeActivityStore(chargePreferences).summary(vehicleId);chargeSummary.setText(text);chargeSummary.setVisibility(text.isEmpty()?GONE:VISIBLE);}
    private void location(LinearLayout body) {
        LinearLayout card=card(body);title(card,AppText.text("Letzter Parkplatz"));
        if(data==null||data.latitude==null||data.longitude==null) {
            LinearLayout empty=column();empty.setGravity(Gravity.CENTER);empty.addView(new DashboardIcon(getContext(),"pin",MUTED),new LayoutParams(dp(38),dp(48)));
            TextView text=label(AppText.text("Noch kein Fahrzeugstandort verfügbar"),14,MUTED);text.setGravity(Gravity.CENTER);empty.addView(text);card.addView(empty,new LayoutParams(-1,dp(280)));
        } else {
            FrameLayout frame=new FrameLayout(getContext());frame.setBackground(shape());frame.setClipToOutline(true);ParkingMap map=new ParkingMap(getContext(),data.latitude,data.longitude,network);frame.addView(map,new FrameLayout.LayoutParams(-1,-1));
            LinearLayout zoom=column();zoom.setBackgroundColor(0xfff6f7f5);
            TextView plus=mapButton("+"),minus=mapButton("−"),center=mapButton("◎");zoom.addView(plus);zoom.addView(minus);zoom.addView(center);
            plus.setContentDescription(AppText.text("Karte vergrößern"));minus.setContentDescription(AppText.text("Karte verkleinern"));center.setContentDescription(AppText.text("Auf Fahrzeug zentrieren"));
            plus.setOnClickListener(v->map.zoom(1));minus.setOnClickListener(v->map.zoom(-1));center.setOnClickListener(v->map.recenter());
            FrameLayout.LayoutParams zoomParams=new FrameLayout.LayoutParams(dp(34),-2,Gravity.TOP|Gravity.START);zoomParams.setMargins(dp(10),dp(10),0,0);frame.addView(zoom,zoomParams);
            TextView attribution=label("© OpenStreetMap contributors",10,0xff154a7d);attribution.setBackgroundColor(0xeef7f8f6);attribution.setPadding(dp(4),dp(3),dp(4),dp(3));
            attribution.setOnClickListener(v->open("https://www.openstreetmap.org/copyright"));
            frame.addView(attribution,new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.END));card.addView(frame,new LayoutParams(-1,dp(310)));
            TextView timestamp=label(DashboardInfo.location(data.positionAt,data.latitude,data.longitude),11,MUTED);timestamp.setPadding(dp(12),dp(10),dp(12),dp(8));timestamp.setGravity(Gravity.CENTER);timestamp.setMaxLines(1);timestamp.setHorizontallyScrolling(false);timestamp.setAutoSizeTextTypeUniformWithConfiguration(9,11,1,android.util.TypedValue.COMPLEX_UNIT_SP);card.addView(timestamp,new LayoutParams(-1,-2));
            TextView external=label(AppText.text("In Karten-App öffnen ↗"),14,TEXT);external.setGravity(Gravity.CENTER);external.setPadding(0,dp(14),0,dp(16));card.addView(external);external.setOnClickListener(v->listener.openMap(data.latitude,data.longitude));
        }
        TextView hint=label(AppText.text("Die Karte zeigt den zuletzt vom Fahrzeughersteller gemeldeten Standort. Sie lädt Karten von OpenStreetMap."),12,MUTED);hint.setGravity(Gravity.CENTER);hint.setPadding(dp(12),dp(10),dp(12),dp(10));body.addView(hint);
    }
    private void status(LinearLayout body) {
        LinearLayout security=card(body);title(security,AppText.text("Status & Sicherheit"));
        detail(security,"alarm",AppText.text("Alarmanlage"),state(data==null?"":data.alarm,"Active",AppText.text("In Betrieb"),"Inactive",AppText.text("Ausgeschaltet")),data!=null&&"Active".equals(data.alarm));
        detail(security,"moving",AppText.text("Fahrzeugstatus"),data==null||data.moving==null?AppText.text("Nicht verfügbar"):data.moving?AppText.text("Bewegt sich"):AppText.text("Bewegt sich nicht"),false);
        detail(security,"lock",AppText.text("Türen (Gesamtstatus)"),locks(data==null?"":data.locks),false);
        detail(security,"door",AppText.text("Fahrertür"),door(data==null?"":data.driver),false);
        detail(security,"door",AppText.text("Beifahrertür"),door(data==null?"":data.passenger),false);
        detail(security,"door",AppText.text("Hintere Tür links"),door(data==null?"":data.rearLeft),false);
        detail(security,"door",AppText.text("Hintere Tür rechts"),door(data==null?"":data.rearRight),false);
        detail(security,"trunk",AppText.text("Kofferraum"),door(data==null?"":data.trunk),false);
    }
    private void history(LinearLayout body){
        LinearLayout chart=card(body);title(chart,AppText.text("Batterieverlauf"));
        chargeSummary=label("",12,MUTED);chargeSummary.setTag("charging_session_summary");chargeSummary.setGravity(Gravity.CENTER);chargeSummary.setPadding(dp(18),0,dp(18),dp(10));chart.addView(chargeSummary,new LayoutParams(-1,-2));updateChargeSummary();
        LayoutParams chartBounds=new LayoutParams(-1,dp(198+BatteryChart.DETAIL_LIFT_DP));chartBounds.topMargin=-dp(BatteryChart.DETAIL_LIFT_DP);
        chart.addView(new BatteryChart(getContext(),selectedRange,history),chartBounds);
        TextView clear=label(AppText.text("Batterieverlauf löschen"),14,TEXT);clear.setGravity(Gravity.CENTER);clear.setMinHeight(dp(48));clear.setEnabled(!working);clear.setOnClickListener(v->listener.clearHistory());TouchFeedback.apply(clear);chart.addView(clear,new LayoutParams(-1,-2));commands.add(clear);
        LinearLayout navigation=row(body);navigation.setGravity(Gravity.CENTER_VERTICAL);navigation.setPadding(0,0,dp(24),0);
        TextView date=label(selectedRange.label()+" ▾",14,TEXT);date.setGravity(Gravity.CENTER);navigation.addView(date,new LayoutParams(0,dp(48),1));date.setMaxLines(2);date.setContentDescription(AppText.text("Zeitraum für den Batterieverlauf auswählen"));TouchFeedback.apply(date);date.setOnClickListener(v->listener.chooseRange(selectedRange));
        TextView previous=label("‹",28,TEXT),next=label("›",28,TEXT);previous.setGravity(Gravity.CENTER);next.setGravity(Gravity.CENTER);
        navigation.addView(previous,new LayoutParams(dp(48),dp(48)));navigation.addView(next,new LayoutParams(dp(48),dp(48)));
        previous.setContentDescription(AppText.english()?"Previous period":"Vorheriger Zeitraum");next.setContentDescription(AppText.english()?"Next period":"Nächster Zeitraum");
        TouchFeedback.apply(previous);TouchFeedback.apply(next);
        previous.setOnClickListener(v->listener.showHistoryRange(selectedRange.shift(-1)));
        next.setEnabled(selectedRange.to.isBefore(LocalDate.now()));
        next.setOnClickListener(v->listener.showHistoryRange(selectedRange.shift(1)));
        BackgroundSettings options=new BackgroundSettings(getContext());TextView hint=label(options.enabled()?(AppText.english()?"Background recording on · ":"Hintergrundaufzeichnung aktiv · ")+options.minutes()+" Min.":(AppText.english()?"Background recording off":"Hintergrundaufzeichnung aus"),11,MUTED);hint.setGravity(Gravity.CENTER);hint.setPadding(dp(10),dp(4),dp(10),dp(12));hint.setOnClickListener(v->listener.settings());body.addView(hint);
    }
    private TextView mapButton(String value){TextView button=label(value,24,0xff252d2c);button.setGravity(Gravity.CENTER);button.setLayoutParams(new LayoutParams(dp(34),dp(36)));TouchFeedback.apply(button);return button;}
    private void open(String uri){try{getContext().startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse(uri)));}catch(Exception ignored){}}
    private void metric(LinearLayout parent,String name,String value){LinearLayout metric=column();metric.setGravity(Gravity.CENTER);TextView caption=label(name,10,0xff9099a4);caption.setGravity(Gravity.CENTER);TextView number=label(value,11,TEXT);number.setSingleLine(true);number.setGravity(Gravity.CENTER);number.setTypeface(null,Typeface.BOLD);metric.addView(caption);LayoutParams params=new LayoutParams(-1,-2);params.topMargin=dp(4);metric.addView(number,params);parent.addView(metric,new LayoutParams(0,-2,1));}
    private void tile(LinearLayout row,String icon,String name,boolean active,boolean command){
        LinearLayout tile=column();tile.setGravity(Gravity.CENTER);tile.setBackground(shape());tile.setPadding(dp(2),dp(7),dp(2),dp(5));
        tile.addView(new DashboardIcon(getContext(),icon,active?YELLOW:MUTED),new LayoutParams(dp(24),dp(24)));
        TextView caption=label(name,10.5f,MUTED);caption.setGravity(Gravity.CENTER);caption.setMaxLines(2);LayoutParams captionParams=new LayoutParams(-1,0,1);captionParams.topMargin=dp(4);tile.addView(caption,captionParams);
        tile.setEnabled(command&&!working);tile.setSelected(active);tile.setContentDescription(name+(active?AppText.text(" · aktiv"):"")+(command&&!remoteReady?AppText.text(" · Fernsteuerung noch nicht aktiviert"):""));
        if(command)TouchFeedback.apply(tile);
        if(command){commands.add(tile);RemoteCommand action=action(icon);tile.setOnClickListener(v->listener.command(action));}
        LayoutParams params=new LayoutParams(0,dp(68),1);if(row.getChildCount()>0)params.leftMargin=dp(7);row.addView(tile,params);
    }
    private RemoteCommand action(String icon){switch(icon){case "wake":return RemoteCommand.WAKE;case "charge":return RemoteCommand.CHARGE_START;case "stop":return RemoteCommand.CHARGE_STOP;case "fan":return RemoteCommand.CLIMATE_START;case "fanoff":return RemoteCommand.CLIMATE_STOP;case "unlock":return RemoteCommand.UNLOCK;case "lock":return RemoteCommand.LOCK;case "horn":return RemoteCommand.HORN;default:return RemoteCommand.LIGHTS;}}
    private LinearLayout row(LinearLayout parent){LinearLayout row=new LinearLayout(getContext());LayoutParams params=new LayoutParams(-1,-2);params.bottomMargin=dp(8);parent.addView(row,params);return row;}
    private LinearLayout card(LinearLayout parent){LinearLayout card=column();card.setBackground(shape());LayoutParams params=new LayoutParams(-1,-2);params.bottomMargin=dp(8);parent.addView(card,params);return card;}
    private GradientDrawable shape(){GradientDrawable drawable=new GradientDrawable();drawable.setColor(CARD);drawable.setCornerRadius(dp(12));drawable.setStroke(dp(1),BORDER);return drawable;}
    private LinearLayout column(){LinearLayout view=new LinearLayout(getContext());view.setOrientation(VERTICAL);return view;}
    private void title(LinearLayout parent,String title){TextView heading=label(title,20,TEXT);heading.setGravity(Gravity.CENTER);heading.setPadding(dp(8),dp(20),dp(8),dp(18));parent.addView(heading);}
    private void detail(LinearLayout parent,String icon,String name,String value,boolean active){
        LinearLayout row=new LinearLayout(getContext());row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(20),0,dp(18),0);
        row.addView(new DashboardIcon(getContext(),icon,active?YELLOW:MUTED),new LayoutParams(dp(22),dp(22)));
        TextView label=label(name,12,MUTED);LayoutParams labelParams=new LayoutParams(0,-2,1);labelParams.leftMargin=dp(18);row.addView(label,labelParams);
        TextView result=label(value,12,MUTED);result.setGravity(Gravity.END);result.setMaxLines(2);row.addView(result,new LayoutParams(-2,-2));parent.addView(row,new LayoutParams(-1,dp(46)));
    }
    private TextView label(String value,float size,int color){TextView view=new TextView(getContext());view.setText(value);view.setTextSize(size);view.setTextColor(color);view.setIncludeFontPadding(false);return view;}
    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
    private static String format(Double value,int precision,String unit){return value==null?"—":String.format(AppText.locale(),"%,."+precision+"f",value)+unit;}
    private static String state(String value,String key1,String text1,String key2,String text2){return key1.equals(value)?text1:key2.equals(value)?text2:AppText.text("Nicht verfügbar");}
    private static String door(String value){return state(value,"Closed",AppText.text("Geschlossen"),"Open",AppText.text("Offen"));}
    private static String locks(String value){return "Locked".equals(value)||"SuperLocked".equals(value)?AppText.text("Verriegelt"):"Unlocked".equals(value)?AppText.text("Entriegelt"):AppText.text("Nicht verfügbar");}
    private static String chargeType(String value){return state(value,"Slow",AppText.text("Langsam"),"Quick",AppText.text("Schnell"));}
    private static String charging(String value){return "InProgress".equals(value)?AppText.text("Wird geladen"):value.isEmpty()?AppText.text("Nicht verfügbar"):AppText.text("Wird nicht geladen");}
    private static String finish(VehicleSnapshot value){
        if(value==null||!"InProgress".equals(value.charging)||value.remainingTime.isEmpty())return AppText.text("Nicht verfügbar");
        try{return Instant.ofEpochMilli(value.receivedAt).plus(Duration.parse(value.remainingTime)).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm"));}catch(Exception e){return AppText.text("Nicht verfügbar");}
    }
    private static String date(String value){try{return Instant.parse(value).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern(AppText.datePattern()+" HH:mm",AppText.locale()));}catch(Exception e){return AppText.text("Zeitpunkt nicht verfügbar");}}

    /** One touch target, including child labels, lamps and all gaps between them. */
    private static final class HeaderIndicators extends LinearLayout {
        HeaderIndicators(Context context){super(context);setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);setFocusable(true);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);}
        @Override public boolean onInterceptTouchEvent(android.view.MotionEvent event){return true;}
    }

    /** Passive status lamp inside the shared header help target. */
    private static final class StatusLamp extends FrameLayout {
        private final View dot;
        private boolean blinking;
        StatusLamp(Context context){super(context);dot=new View(context);float density=getResources().getDisplayMetrics().density;int diameter=Math.round(12*density);addView(dot,new FrameLayout.LayoutParams(diameter,diameter,Gravity.CENTER));setFocusable(false);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);}
        void blink(boolean value){blinking=value;updateBlink();}
        private void updateBlink(){
            if(blinking&&isShown()){
                if(dot.getAnimation()==null){android.view.animation.AlphaAnimation pulse=new android.view.animation.AlphaAnimation(1f,0.15f);pulse.setDuration(500);pulse.setRepeatMode(android.view.animation.Animation.REVERSE);pulse.setRepeatCount(android.view.animation.Animation.INFINITE);dot.startAnimation(pulse);}
            }else dot.clearAnimation();
        }
        @Override protected void onAttachedToWindow(){super.onAttachedToWindow();updateBlink();}
        @Override protected void onDetachedFromWindow(){dot.clearAnimation();super.onDetachedFromWindow();}
        @Override protected void onWindowVisibilityChanged(int visibility){super.onWindowVisibilityChanged(visibility);if(dot!=null)updateBlink();}
        void state(boolean active,String hint){state(active,hint,false);}
        void state(boolean active,String hint,boolean error){
            setSelected(active);setContentDescription(hint);
            GradientDrawable lamp=new GradientDrawable();lamp.setShape(GradientDrawable.OVAL);lamp.setColor(error?0xffef5350:active?0xff43b44a:0xff69717b);lamp.setStroke(Math.max(1,Math.round(getResources().getDisplayMetrics().density)),error?0xffef9a9a:active?0xff81c784:0xff8a929c);dot.setBackground(lamp);
        }
    }

    private static final class BatteryGauge extends View {
        private final Double level;
        BatteryGauge(Context context,Double level){super(context);this.level=level;setContentDescription(level==null?AppText.text("Ladestand unbekannt"):AppText.text("Ladestand ")+level+AppText.text(" Prozent"));}
        @Override protected void onDraw(Canvas c){super.onDraw(c);float d=getResources().getDisplayMetrics().density;Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setShader(new LinearGradient(0,0,getWidth(),0,new int[]{0xffdb4437,0xffffa600,0xff43a047},new float[]{0,.15f,1},Shader.TileMode.CLAMP));
            c.drawRoundRect(0,4*d,getWidth(),20*d,8*d,8*d,p);p.setShader(null);
            if(level!=null){float x=Math.max(2*d,Math.min(getWidth()-2*d,getWidth()*(float)(level/100)));p.setColor(0xff151719);c.drawRoundRect(x-2.8f*d,0,x+2.8f*d,24*d,2*d,2*d,p);p.setColor(TEXT);c.drawRoundRect(x-1.6f*d,d,x+1.6f*d,23*d,1.6f*d,1.6f*d,p);}
        }
    }
}
