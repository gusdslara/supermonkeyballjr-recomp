// GLUpdateNotice.m — aviso de versão nova no iPhone e no iPad, a partir de apps.gustavolara.pro.
// Cópia única em apps-hub/ios; não edite dentro dos apps.
//
// O iOS não deixa um app instalado por fora da App Store trocar a si mesmo. Aqui o app só avisa e abre o
// download do .ipa; quem instala é o mesmo programa usado da primeira vez (AltStore, SideStore, Sideloadly).
//
// Uso: compile este arquivo com ARC e ponha no Info.plist GLUpdaterAppId = <id do app no hub>.
// Não há chamada a fazer: a classe se registra ao carregar. Testes: GL_APPS_BASE_URL no ambiente.
#import <UIKit/UIKit.h>

#if !__has_feature(objc_arc)
#error "GLUpdateNotice.m precisa de -fobjc-arc"
#endif

static NSString *const kSnooze = @"gl_updater_snooze_until";
static NSString *const kSnoozeVersion = @"gl_updater_snooze_version";
static const NSTimeInterval kSnoozeSeconds = 24 * 60 * 60;
static const NSTimeInterval kThrottleSeconds = 10 * 60;

static NSString *GLText(NSString *pt, NSString *en, NSString *es, NSString *fr) {
    NSString *lang = NSLocale.preferredLanguages.firstObject.lowercaseString ?: @"en";
    if ([lang hasPrefix:@"pt"]) return pt;
    if ([lang hasPrefix:@"es"]) return es;
    if ([lang hasPrefix:@"fr"]) return fr;
    return en;
}

static UIColor *GLRgb(uint32_t v) {
    return [UIColor colorWithRed:((v >> 16) & 255) / 255.0 green:((v >> 8) & 255) / 255.0 blue:(v & 255) / 255.0 alpha:1];
}

/// Mesmos tokens de cor do GlDialog.java, em claro e escuro.
static UIColor *GLColor(uint32_t light, uint32_t dark) {
    return [UIColor colorWithDynamicProvider:^UIColor *(UITraitCollection *t) {
        return GLRgb(t.userInterfaceStyle == UIUserInterfaceStyleDark ? dark : light);
    }];
}

@interface GLNoticeController : UIViewController
@property(nonatomic, copy) NSString *version;
@property(nonatomic, copy) NSString *notes;
@property(nonatomic, copy) void (^onAnswer)(BOOL download);
@property(nonatomic) UIInterfaceOrientationMask mask;
@end

@implementation GLNoticeController

// Mantém a posição em que o app já estava (os jogos são só deitados).
- (UIInterfaceOrientationMask)supportedInterfaceOrientations { return self.mask; }

- (UILabel *)label:(NSString *)text size:(CGFloat)size weight:(UIFontWeight)weight color:(UIColor *)color {
    UILabel *l = [UILabel new];
    l.text = text;
    l.numberOfLines = 0;
    l.textColor = color;
    l.font = [UIFontMetrics.defaultMetrics scaledFontForFont:[UIFont systemFontOfSize:size weight:weight]];
    l.adjustsFontForContentSizeCategory = YES;
    return l;
}

- (UIButton *)button:(NSString *)title primary:(BOOL)primary action:(SEL)action {
    UIButton *b = [UIButton buttonWithType:UIButtonTypeSystem];
    [b setTitle:title forState:UIControlStateNormal];
    [b setTitleColor:primary ? UIColor.whiteColor : GLColor(0x1A1A19, 0xECEBE6) forState:UIControlStateNormal];
    b.titleLabel.font = [UIFont systemFontOfSize:15 weight:UIFontWeightMedium];
    b.backgroundColor = primary ? GLRgb(0xDD206B) : UIColor.clearColor;
    b.layer.cornerRadius = 12;
    if (!primary) {
        b.layer.borderWidth = 1;
        b.layer.borderColor = GLRgb(self.traitCollection.userInterfaceStyle == UIUserInterfaceStyleDark ? 0x43413C : 0xCFCCC3).CGColor;
    }
    [b.heightAnchor constraintGreaterThanOrEqualToConstant:48].active = YES;
    [b addTarget:self action:action forControlEvents:UIControlEventTouchUpInside];
    return b;
}

- (void)viewDidLoad {
    [super viewDidLoad];
    self.view.backgroundColor = [UIColor colorWithWhite:0 alpha:0.6];
    self.view.accessibilityViewIsModal = YES;

    UIColor *ink = GLColor(0x1A1A19, 0xECEBE6), *muted = GLColor(0x5F5E59, 0xA7A59E);
    NSBundle *app = NSBundle.mainBundle;
    NSString *name = [app objectForInfoDictionaryKey:@"CFBundleDisplayName"] ?: [app objectForInfoDictionaryKey:@"CFBundleName"] ?: @"";

    UILabel *title = [self label:GLText(@"Atualização disponível", @"Update available", @"Actualización disponible", @"Mise à jour disponible")
                            size:20 weight:UIFontWeightBold color:ink];
    title.accessibilityTraits = UIAccessibilityTraitHeader;
    UILabel *what = [self label:[NSString stringWithFormat:GLText(@"%@ %@ já pode ser baixado.", @"%@ %@ is ready to download.",
                                                                 @"%@ %@ ya se puede descargar.", @"%@ %@ peut être téléchargé."), name, self.version]
                           size:15 weight:UIFontWeightRegular color:muted];
    UILabel *how = [self label:GLText(
        @"O iPhone não deixa o app se atualizar sozinho. Baixe o arquivo e instale por cima, com o mesmo programa e o mesmo Apple ID da primeira vez. Assim seus dados continuam. Não apague o app antes.",
        @"iPhone doesn't let this app update itself. Download the file and install it over the current one, with the same tool and Apple ID you used the first time. That keeps your data. Don't delete the app first.",
        @"El iPhone no deja que la app se actualice sola. Descarga el archivo e instálalo encima, con el mismo programa y el mismo Apple ID de la primera vez. Así conservas tus datos. No borres la app antes.",
        @"L'iPhone ne laisse pas l'app se mettre à jour seule. Téléchargez le fichier et installez-le par-dessus, avec le même outil et le même identifiant Apple que la première fois. Vos données sont conservées. Ne supprimez pas l'app avant.")
                          size:13.5 weight:UIFontWeightRegular color:muted];

    UIStackView *text = [[UIStackView alloc] initWithArrangedSubviews:@[ title, what ]];
    if (self.notes.length) [text addArrangedSubview:[self label:self.notes size:15 weight:UIFontWeightRegular color:ink]];
    [text addArrangedSubview:how];
    text.axis = UILayoutConstraintAxisVertical;
    text.spacing = 12;

    UIStackView *buttons = [[UIStackView alloc] initWithArrangedSubviews:@[
        [self button:GLText(@"Agora não", @"Not now", @"Ahora no", @"Pas maintenant") primary:NO action:@selector(later)],
        [self button:GLText(@"Baixar", @"Download", @"Descargar", @"Télécharger") primary:YES action:@selector(download)],
    ]];
    buttons.spacing = 12;
    buttons.distribution = UIStackViewDistributionFillEqually;

    UIView *card = [UIView new];
    card.backgroundColor = GLColor(0xFFFFFF, 0x1C1C1A);
    card.layer.cornerRadius = 20;
    card.clipsToBounds = YES;
    UIScrollView *scroll = [UIScrollView new]; // tela baixa: o texto rola e os botões ficam à vista
    for (UIView *v in @[ card, scroll, text, buttons ]) v.translatesAutoresizingMaskIntoConstraints = NO;
    [self.view addSubview:card];
    [card addSubview:scroll];
    [card addSubview:buttons];
    [scroll addSubview:text];

    UILayoutGuide *safe = self.view.safeAreaLayoutGuide;
    NSLayoutConstraint *wide = [card.widthAnchor constraintEqualToConstant:420];
    wide.priority = UILayoutPriorityDefaultHigh;
    NSLayoutConstraint *fit = [scroll.heightAnchor constraintEqualToAnchor:text.heightAnchor constant:28];
    fit.priority = UILayoutPriorityDefaultHigh;
    [NSLayoutConstraint activateConstraints:@[
        wide, fit,
        [card.centerXAnchor constraintEqualToAnchor:safe.centerXAnchor],
        [card.centerYAnchor constraintEqualToAnchor:safe.centerYAnchor],
        [card.widthAnchor constraintLessThanOrEqualToAnchor:safe.widthAnchor constant:-32],
        [card.heightAnchor constraintLessThanOrEqualToAnchor:safe.heightAnchor constant:-24],
        [scroll.topAnchor constraintEqualToAnchor:card.topAnchor],
        [scroll.leadingAnchor constraintEqualToAnchor:card.leadingAnchor],
        [scroll.trailingAnchor constraintEqualToAnchor:card.trailingAnchor],
        [text.topAnchor constraintEqualToAnchor:scroll.contentLayoutGuide.topAnchor constant:24],
        [text.bottomAnchor constraintEqualToAnchor:scroll.contentLayoutGuide.bottomAnchor constant:-4],
        [text.leadingAnchor constraintEqualToAnchor:card.leadingAnchor constant:24],
        [text.trailingAnchor constraintEqualToAnchor:card.trailingAnchor constant:-24],
        [buttons.topAnchor constraintEqualToAnchor:scroll.bottomAnchor constant:12],
        [buttons.leadingAnchor constraintEqualToAnchor:card.leadingAnchor constant:24],
        [buttons.trailingAnchor constraintEqualToAnchor:card.trailingAnchor constant:-24],
        [buttons.bottomAnchor constraintEqualToAnchor:card.bottomAnchor constant:-16],
    ]];
}

- (void)later { self.onAnswer(NO); }
- (void)download { self.onAnswer(YES); }

@end

@interface GLUpdateNotice : NSObject
@end

@implementation GLUpdateNotice

static UIWindow *window;
static NSDate *lastCheck;

+ (void)load {
    [NSNotificationCenter.defaultCenter addObserver:self selector:@selector(check)
                                               name:UIApplicationDidBecomeActiveNotification object:nil];
}

+ (NSURL *)base {
    NSString *test = NSProcessInfo.processInfo.environment[@"GL_APPS_BASE_URL"];
    return [NSURL URLWithString:test.length ? test : @"https://apps.gustavolara.pro"];
}

+ (void)check {
    NSString *app = [NSBundle.mainBundle objectForInfoDictionaryKey:@"GLUpdaterAppId"];
    NSString *current = [NSBundle.mainBundle objectForInfoDictionaryKey:@"CFBundleShortVersionString"];
    if (!app.length || !current.length || window) return;
    if (lastCheck && -lastCheck.timeIntervalSinceNow < kThrottleSeconds) return;
    lastCheck = NSDate.date;

    NSURL *base = self.base;
    NSURL *url = [NSURL URLWithString:[NSString stringWithFormat:@"/v1/%@/ios.json", app] relativeToURL:base];
    NSURLRequest *request = [NSURLRequest requestWithURL:url cachePolicy:NSURLRequestReloadIgnoringLocalCacheData timeoutInterval:15];
    [[NSURLSession.sharedSession dataTaskWithRequest:request completionHandler:^(NSData *data, NSURLResponse *response, NSError *error) {
        if (error || ![response isKindOfClass:NSHTTPURLResponse.class] || ((NSHTTPURLResponse *)response).statusCode != 200) return;
        NSDictionary *m = [NSJSONSerialization JSONObjectWithData:data options:0 error:nil];
        if (![m isKindOfClass:NSDictionary.class]) return;
        NSString *version = m[@"version"], *link = m[@"url"], *notes = m[@"notes"];
        if (![version isKindOfClass:NSString.class] || ![link isKindOfClass:NSString.class]) return;
        if ([version compare:current options:NSNumericSearch] != NSOrderedDescending) return;
        NSURL *file = [NSURL URLWithString:link];
        // O download só pode vir do mesmo servidor do manifesto.
        if (![file.scheme isEqualToString:base.scheme] || ![file.host isEqualToString:base.host]) return;
        dispatch_async(dispatch_get_main_queue(), ^{
            [self show:version notes:[notes isKindOfClass:NSString.class] ? notes : @"" file:file];
        });
    }] resume];
}

+ (void)show:(NSString *)version notes:(NSString *)notes file:(NSURL *)file {
    NSUserDefaults *prefs = NSUserDefaults.standardUserDefaults;
    if (window) return;
    if ([[prefs stringForKey:kSnoozeVersion] isEqualToString:version] && [prefs doubleForKey:kSnooze] > NSDate.date.timeIntervalSince1970) return;
    UIWindowScene *scene;
    for (UIScene *s in UIApplication.sharedApplication.connectedScenes) {
        if ([s isKindOfClass:UIWindowScene.class] && s.activationState == UISceneActivationStateForegroundActive) scene = (UIWindowScene *)s;
    }
    if (!scene) {
        lastCheck = nil; // app foi para o fundo: tenta de novo quando voltar
        return;
    }
    UIWindow *previous;
    for (UIWindow *w in scene.windows) if (w.isKeyWindow) previous = w;

    GLNoticeController *c = [GLNoticeController new];
    c.version = version;
    c.notes = notes;
    c.mask = 1 << scene.interfaceOrientation;
    c.onAnswer = ^(BOOL download) {
        // As duas respostas adiam 24 h: quem baixou ainda vai instalar, e o aviso não deve voltar enquanto isso.
        [prefs setObject:version forKey:kSnoozeVersion];
        [prefs setDouble:NSDate.date.timeIntervalSince1970 + kSnoozeSeconds forKey:kSnooze];
        window.hidden = YES;
        window = nil;
        [previous makeKeyWindow];
        if (download) [UIApplication.sharedApplication openURL:file options:@{} completionHandler:nil];
    };
    window = [[UIWindow alloc] initWithWindowScene:scene];
    window.windowLevel = UIWindowLevelAlert + 1;
    window.rootViewController = c;
    [window makeKeyAndVisible];
}

@end
