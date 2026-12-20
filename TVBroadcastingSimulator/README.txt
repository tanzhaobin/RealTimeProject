TV PROGRAMME SCHEDULING AND BROADCASTING SIMULATOR  (completed version)
=======================================================================

RUN IN INTELLIJ IDEA
1. Extract the ZIP, then File > Open > select the TVBroadcastingSimulator folder.
2. Mark "src" as Sources Root if IntelliJ does not do it automatically.
3. Run src/tvbroadcasting/Main.java (main method). Press "Start All".
(Java 17 or newer is needed.)

RUN FROM COMMAND LINE
  Windows : run.bat        Linux/Mac : ./run.sh
  Tests only: java -cp out tvbroadcasting.service.ConcurrentTesting

RESPONSIBILITY DIVISION (files per person)
Person 1  Channel management + main interface
          model/Channel, ChannelStatus | manager/ChannelManager
          ui/MainFrame, DashboardPanel, ChannelCard, DashboardRefreshTask, Theme
Person 2  Programme management + scheduling
          model/Programme | manager/ScheduleManager | ui/TimetablePanel
Person 3  Broadcasting + advertisements
          model/Advertisement | service/BroadcastingTask, AdvertisementTask
          ui/AdvertisementPanel
Person 4  Emergency announcement + timetable adjustment
          model/EmergencyAlert, AdjustmentReport | service/EmergencyTask,
          TimetableAdjustmentTask, EmergencyDecisionHandler | ui/EmergencyPanel
Person 5  Concurrency + integration + testing
          service/ThreadController, ConcurrencyManager, ConcurrentTesting,
          ActivityLog | ui/ConcurrencyLabPanel

WHAT WAS ADDED / COMPLETED
- Dashboard: live card per channel (status, current/next programme, countdown, progress
  bar, advertisement info, emergency strip), summary tiles, per-channel Start/Stop/Pause,
  add channel, live activity log.
- Programmes: title, category, START TIME, END TIME, duration; add/edit/delete with
  validation; overlap prevention; programme states (ON AIR/NEXT/UPCOMING/DONE/SKIPPED).
- Emergency Centre: choose emergency TYPE (weather, flood, fire, earthquake, ...),
  SEVERITY, message and DURATION; TV-style preview and live on-air view with countdown;
  target one channel or all; history table; end early; Resume or Skip decision afterwards.
- Timetable adjustment: reported delay shifts upcoming programmes, resolves conflicts,
  shows a before/after report; channel waits on STANDBY until delayed programme is due.
- Advertisements: queue per channel, duration, number of plays, add/remove.
- Concurrency Lab: 8 automated tests (34 checks) for threads, joining, emergency
  wait/notifyAll, synchronized, AtomicInteger, ReentrantLock/tryLock, deadlock
  (and ordered-lock prevention), starvation (fair lock), parallel streams.
