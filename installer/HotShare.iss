#define Ver "4.0.0"
[Setup]
AppId=HotShare
AppName=HotShare
AppVersion={#Ver}
AppPublisher=Mr.PC
DefaultDirName={localappdata}\Programs\HotShare
DisableProgramGroupPage=yes
DisableDirPage=no
PrivilegesRequired=lowest
ArchitecturesAllowed=x64compatible
OutputDir=..\out
OutputBaseFilename=HotShare-Setup
SetupIconFile=..\brand\hotshare.ico
UninstallDisplayIcon={app}\HotShare.exe
Compression=lzma2
SolidCompression=yes
WizardStyle=modern
CloseApplications=force
[Languages]
#if FileExists(AddBackslash(SourcePath) + "Farsi.isl")
Name: "fa"; MessagesFile: "Farsi.isl"
#endif
Name: "en"; MessagesFile: "compiler:Default.isl"
[Tasks]
Name: "desktopicon"; Description: "{cm:CreateDesktopIcon}"
[Files]
Source: "..\payload\HotShare.exe"; DestDir: "{app}"; Flags: ignoreversion
Source: "..\payload\HotShare.apk"; DestDir: "{app}"; Flags: ignoreversion skipifsourcedoesntexist
[Icons]
Name: "{userprograms}\HotShare"; Filename: "{app}\HotShare.exe"
Name: "{userdesktop}\HotShare"; Filename: "{app}\HotShare.exe"; Tasks: desktopicon
[Registry]
; remove the entry left by the old mini-installer
Root: HKCU; Subkey: "Software\Microsoft\Windows\CurrentVersion\Uninstall\HotShare"; Flags: deletekey
[Run]
Filename: "{app}\HotShare.exe"; Description: "{cm:LaunchProgram,HotShare}"; Flags: nowait postinstall skipifsilent
[UninstallRun]
Filename: "{app}\HotShare.exe"; Parameters: "--restore-proxy"; RunOnceId: "proxy"; Flags: runhidden
Filename: "{sys}\taskkill.exe"; Parameters: "/F /IM HotShare.exe"; RunOnceId: "kill"; Flags: runhidden
