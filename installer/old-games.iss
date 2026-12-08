; Установщик Old Games: мастер установки, выбор папки, прогресс и ярлык.
; Собирается installer/build-installer.ps1; вручную — ISCC.exe с теми же /D.
; Переопределяемые извне значения нужны, чтобы пути не зависели от cwd.

#ifndef AppVersion
  #define AppVersion "0.1.0-alpha"
#endif
#ifndef AppVersionNumeric
  #define AppVersionNumeric "0.1.0.0"
#endif
#ifndef ProjectRoot
  #define ProjectRoot ".."
#endif
#ifndef AppImageDir
  #define AppImageDir ProjectRoot + "\build\installer\app-image\Old Games"
#endif
#ifndef OutputDir
  #define OutputDir ProjectRoot + "\build\installer\setup"
#endif
#ifndef BrandingDir
  #define BrandingDir ProjectRoot + "\installer\branding"
#endif

#define AppName "Old Games"
#define AppExeName "Old Games.exe"
#define AppPublisher "Old Games"
#define AppURL "https://github.com/IvanMTD/old-games"

[Setup]
AppId={{8E1F4D1A-6B2C-4E77-9A31-5D8C0B7F2A64}
AppName={#AppName}
AppVersion={#AppVersion}
AppVerName={#AppName} {#AppVersion}
AppPublisher={#AppPublisher}
AppPublisherURL={#AppURL}
AppSupportURL={#AppURL}
AppUpdatesURL={#AppURL}
AppCopyright=© 2026 {#AppPublisher}
VersionInfoVersion={#AppVersionNumeric}
VersionInfoTextVersion={#AppVersion}
VersionInfoDescription={#AppName} Setup
VersionInfoProductName={#AppName}
VersionInfoProductVersion={#AppVersionNumeric}
VersionInfoCompany={#AppPublisher}

DefaultDirName={localappdata}\Programs\Old Games
DefaultGroupName={#AppName}
DisableProgramGroupPage=yes
DisableReadyPage=yes
DisableWelcomePage=no
PrivilegesRequired=lowest
OutputDir={#OutputDir}
OutputBaseFilename=OldGamesSetup-{#AppVersion}
SetupIconFile={#BrandingDir}\old-games.ico
UninstallDisplayIcon={app}\{#AppExeName}
UninstallDisplayName={#AppName}
WizardStyle=modern
WizardImageFile={#BrandingDir}\wizard-large.bmp
WizardImageStretch=no
WizardSmallImageFile={#BrandingDir}\wizard-small.bmp
WizardSizePercent=100
Compression=lzma2/max
SolidCompression=yes
LZMAUseSeparateProcess=yes
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
MinVersion=10.0
CloseApplications=yes
RestartApplications=no
UsePreviousAppDir=yes

[Languages]
Name: "russian"; MessagesFile: "compiler:Languages\Russian.isl"

[Files]
Source: "{#AppImageDir}\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs createallsubdirs

[Icons]
Name: "{autoprograms}\Old Games"; Filename: "{app}\{#AppExeName}"; WorkingDir: "{app}"; Comment: "Сборник классических аркад в средневековом стиле"
Name: "{autodesktop}\Old Games"; Filename: "{app}\{#AppExeName}"; WorkingDir: "{app}"; Comment: "Сборник классических аркад в средневековом стиле"

[Run]
Filename: "{app}\{#AppExeName}"; Description: "{cm:LaunchProgram,{#AppName}}"; Flags: nowait postinstall skipifsilent

[UninstallDelete]
Type: filesandordirs; Name: "{app}\.lwjgl"

[Code]
var
  AlphaStatusLabel: TNewStaticText;

procedure InitializeWizard();
begin
  WizardForm.WelcomeLabel1.Caption := 'Добро пожаловать в Old Games';
  WizardForm.WelcomeLabel2.Caption :=
    'Сборник классических аркад в средневековом стиле: Понг, Теннис, Змейка, ' +
    'Тетрис, Арканоид, Space Invaders и Танки. Сейчас доступен Понг — десять ' +
    'уровней, три жизни и рекорды. Остальные игры появятся в следующих версиях.' + #13#10 + #13#10 +
    'Установщик копирует игру вместе со встроенной Java в выбранную папку и ' +
    'добавляет ярлык на рабочий стол.';

  AlphaStatusLabel := TNewStaticText.Create(WizardForm);
  AlphaStatusLabel.Parent := WizardForm.WelcomeLabel2.Parent;
  AlphaStatusLabel.Left := WizardForm.WelcomeLabel2.Left;
  AlphaStatusLabel.Width := WizardForm.WelcomeLabel2.Width;
  AlphaStatusLabel.AutoSize := False;
  AlphaStatusLabel.WordWrap := True;
  AlphaStatusLabel.Height := ScaleY(30);
  AlphaStatusLabel.Top := WizardForm.WelcomeLabel2.Parent.Height -
    AlphaStatusLabel.Height - ScaleY(8);
  AlphaStatusLabel.Caption := 'АЛЬФА {#AppVersion} — игра в стадии разработки';
  AlphaStatusLabel.Font.Color := clMaroon;
  AlphaStatusLabel.Font.Style := [fsBold];

  WizardForm.FinishedHeadingLabel.Caption := 'Установка завершена';
end;

procedure CurPageChanged(CurPageID: Integer);
begin
  if CurPageID = wpFinished then
    WizardForm.FinishedLabel.Caption :=
      'Old Games установлена в папку:' + #13#10 +
      ExpandConstant('{app}') + #13#10#13#10 +
      'Ярлык «Old Games» добавлен на рабочий стол.';
end;
