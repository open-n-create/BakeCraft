// BakeProof: game stub + mods baked in at build time. No JIT, no JVM,
// no mod loading on phone - registry below was compiled in by pipeline.py.
#include "generated_mods.h"
typedef unsigned long size_t; typedef long NSInteger; typedef unsigned long NSUInteger;
typedef signed char BOOL; typedef void *id; typedef void *SEL; typedef void *Class;
typedef struct { double x, y; } CGPoint;
typedef struct { double w, h; } CGSize;
typedef struct { CGPoint origin; CGSize size; } CGRect;
#define NULL ((void*)0)
#define YES 1
extern id objc_getClass(const char *);
extern SEL sel_registerName(const char *);
extern id objc_msgSend(id, SEL, ...);
extern Class objc_allocateClassPair(Class, const char *, size_t);
extern void objc_registerClassPair(Class);
extern BOOL class_addMethod(Class, SEL, void *, const char *);
extern int UIApplicationMain(int, char **, id, id);
extern int snprintf(char *, size_t, const char *, ...);
typedef struct FILE FILE;
extern FILE *fopen(const char *, const char *);
extern int fclose(FILE *); extern int fprintf(FILE *, const char *, ...);
extern char *getenv(const char *);
typedef struct { long tv_sec; long tv_nsec; } timespec_t;
extern int clock_gettime(int, timespec_t *);
static double now_s(void){ timespec_t ts; clock_gettime(0, &ts); return ts.tv_sec + ts.tv_nsec/1e9; }
typedef id (*FnId)(id, SEL); typedef id (*FnIdId)(id, SEL, id);
typedef id (*FnIdCStr)(id, SEL, const char *); typedef id (*FnIdRect)(id, SEL, CGRect);
typedef id (*FnId4D)(id, SEL, double, double, double, double);
typedef id (*FnId2D)(id, SEL, double, double);
typedef void (*FnVoidId)(id, SEL, id); typedef void (*FnVoidLong)(id, SEL, NSInteger);
typedef void (*FnVoidBool)(id, SEL, BOOL); typedef CGRect (*FnRect)(id, SEL);
static SEL S(const char *n){ return sel_registerName(n); }
static id CLS(const char *n){ return objc_getClass(n); }
static id STR(const char *s){ return ((FnIdCStr)objc_msgSend)(CLS("NSString"), S("stringWithUTF8String:"), s); }
static id NEW(const char *cls){ return ((FnId)objc_msgSend)(((FnId)objc_msgSend)(CLS(cls), S("alloc")), S("init")); }
static id NEWF(const char *cls, CGRect f){ return ((FnIdRect)objc_msgSend)(((FnId)objc_msgSend)(CLS(cls), S("alloc")), S("initWithFrame:"), f); }
static CGRect R(double x,double y,double w,double h){ CGRect r; r.origin.x=x;r.origin.y=y;r.size.w=w;r.size.h=h; return r; }

static unsigned char chunk[16*64*16];
static unsigned hash2(int x,int z){ unsigned h=(unsigned)(x*374761393+z*668265263); h=(h^(h>>13))*1274126177u; return h^(h>>16); }
static long mesh_once(void){
  for(int x=0;x<16;x++)for(int z=0;z<16;z++){
    int h=20+(int)(hash2(x,z)%24);
    for(int y=0;y<64;y++) chunk[(y*16+z)*16+x]=(y<h)?1:0;
  }
  long faces=0;
  const int dx[6]={1,-1,0,0,0,0},dy[6]={0,0,1,-1,0,0},dz[6]={0,0,0,0,1,-1};
  for(int y=0;y<64;y++)for(int z=0;z<16;z++)for(int x=0;x<16;x++){
    if(!chunk[(y*16+z)*16+x])continue;
    for(int d=0;d<6;d++){int nx=x+dx[d],ny=y+dy[d],nz=z+dz[d];
      if(nx<0||nx>15||ny<0||ny>63||nz<0||nz>15||!chunk[(ny*16+nz)*16+nx])faces++;}
  }
  return faces;
}
static char g_text[2048];
static void run(void){
  unsigned h=2166136261u; int off=0;
  off+=snprintf(g_text+off,sizeof(g_text)-off,"BakeProof: mods baked in, no JIT\n");
  for(int i=0;i<BAKED_MOD_COUNT;i++)
    off+=snprintf(g_text+off,sizeof(g_text)-off,"mod: %s\n",BAKED_MODS[i]);
  for(int i=0;i<BAKED_ENTRY_COUNT;i++){
    off+=snprintf(g_text+off,sizeof(g_text)-off,"  %s %s:%s\n",
      BAKED_ENTRIES[i].mod_id,BAKED_ENTRIES[i].kind,BAKED_ENTRIES[i].name);
    const char *s=BAKED_ENTRIES[i].name;
    while(*s){h=(h^(unsigned char)*s++)*16777619u;}
  }
  int iters=2000; long faces=0; double t0=now_s();
  for(int i=0;i<iters;i++) faces=mesh_once();
  double dt=now_s()-t0;
  snprintf(g_text+off,sizeof(g_text)-off,
    "entries=%d checksum=%08x\nchunk meshing x%d faces=%ld\ntime=%.3fs chunks/sec=%.0f\n",
    BAKED_ENTRY_COUNT,h,iters,faces,dt,iters/dt);
  char path[1024]; const char *home=getenv("HOME");
  snprintf(path,sizeof(path),"%s/Documents/result.txt",home?home:".");
  FILE *f=fopen(path,"w"); if(f){fprintf(f,"%s",g_text);fclose(f);}
}
static id g_window;
static BOOL appDidFinish(id self,id app,id opts){
  (void)self;(void)opts; run();
  CGRect bounds=((FnRect)objc_msgSend)(((FnId)objc_msgSend)(CLS("UIScreen"),S("mainScreen")),S("bounds"));
  g_window=NEWF("UIWindow",bounds);
  id vc=NEW("UIViewController");
  id view=((FnId)objc_msgSend)(vc,S("view"));
  ((FnVoidId)objc_msgSend)(view,S("setBackgroundColor:"),
    ((FnId4D)objc_msgSend)(CLS("UIColor"),S("colorWithRed:green:blue:alpha:"),0.05,0.08,0.05,1.0));
  id label=NEWF("UILabel",R(20,80,bounds.size.w-40,bounds.size.h-160));
  ((FnVoidId)objc_msgSend)(label,S("setText:"),STR(g_text));
  ((FnVoidId)objc_msgSend)(label,S("setTextColor:"),
    ((FnId4D)objc_msgSend)(CLS("UIColor"),S("colorWithRed:green:blue:alpha:"),0.6,1.0,0.6,1.0));
  ((FnVoidId)objc_msgSend)(label,S("setFont:"),
    ((FnId2D)objc_msgSend)(CLS("UIFont"),S("systemFontOfSize:weight:"),16.0,0.0));
  ((FnVoidLong)objc_msgSend)(label,S("setNumberOfLines:"),0);
  ((FnVoidId)objc_msgSend)(view,S("addSubview:"),label);
  ((FnVoidId)objc_msgSend)(g_window,S("setRootViewController:"),vc);
  ((FnVoidBool)objc_msgSend)(g_window,S("makeKeyAndVisible"),YES);
  return YES;
}
int main(int argc,char **argv){
  Class d=objc_allocateClassPair((Class)CLS("NSObject"),"BakeAppDelegate",0);
  class_addMethod(d,S("application:didFinishLaunchingWithOptions:"),(void*)appDidFinish,"c@:@@");
  objc_registerClassPair(d);
  return UIApplicationMain(argc,argv,NULL,STR("BakeAppDelegate"));
}
