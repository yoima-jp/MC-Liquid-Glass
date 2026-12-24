#version 330
#extension GL_ARB_separate_shader_objects : require

// Adapted from bilalgursen/liquid-glass, engine.ts and controls/glass/runtime.ts (MIT).
uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform sampler2D Sampler2;
layout(location = 0) in vec2 point;
layout(location = 1) flat in vec2 halfSize;
layout(location = 2) flat in vec4 motion;
layout(location = 3) flat in vec2 pointer;
layout(location = 4) flat in vec2 slider;
layout(location = 5) flat in vec2 hit;
layout(location = 6) flat in vec4 flash;
layout(location = 7) flat in int row;
layout(location = 0) out vec4 fragColor;

// Mode (clear/light/dark), clear material tint, refraction and shadow multipliers.
layout(location = 8) flat in vec4 style;
layout(location = 9) flat in int strongRefraction;
#define CLEAR (style.x < 0.5 || style.x > 2.5)
#define CLEAR_PANELS (style.x > 2.5)
#define DARK (style.x > 1.5 && style.x < 2.5)
#define SURFACE ((DARK ? vec3(23,24,28) : vec3(222,223,226))/255.0)
#define TRACK ((DARK ? vec3(52,53,59) : vec3(198,197,201))/255.0)

float box(vec2 p, vec2 b, float r) {
    vec2 q = abs(p) - b + r;
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
}

float dim(float x) { return pow(clamp(x, 0.0, 1.0), 1.0 / 2.2); }

float melt(float a, float b, float k) {
    float t = clamp(0.5 + 0.5 * (a - b) / k, 0.0, 1.0);
    return mix(a, b, t) - k * t * (1.0 - t);
}

// As in engine.ts blobSoft, the blend radius peaks at the trigger centre.
float popupDistance(vec2 pos, vec2 sag, vec2 anchor, vec2 panel, float radius, float softness, float neck, float small) {
    float n=pos.x/neck;
    float k=softness*exp(0.2-sqrt(n*n+0.04));
    k*=mix(1.0,smoothstep(-anchor.y,0.0,pos.y*sign(hit.y)),small);
    return melt(box(pos-sag,anchor,min(anchor.x,anchor.y)),box(pos-hit,panel,radius),max(k,0.001));
}

float lensHeight(float d, float bevel) {
    float t = pow(clamp(-d / bevel, 0.0, 1.0), 1.0 / 1.4);
    return sqrt(1.0 - (1.0 - t) * (1.0 - t));
}

// Signed distance coverage of the two layered, round-ended fills in drawTrack.
vec4 track(vec2 p, float lengthX, float fill, float aa) {
    float d = box(p, vec2(lengthX, 16.0), 16.0);
    float w = max(16.0, fill * lengthX);
    float f = box(p + vec2(lengthX - w, 0.0), vec2(w, 16.0), 16.0);
    float a = clamp(0.5 - d / aa, 0.0, 1.0);
    float b = fill > 0.0 ? clamp(0.5 - f / aa, 0.0, 1.0) : 0.0;
    return mix(vec4(TRACK, 1.0) * a, vec4(vec3(50,145,255) / 255.0, 1.0), b);
}

vec3 readScene(vec2 offset);

vec3 trackGlass(vec2 p, vec2 pixel, float lengthX, float fill, float aa) {
    // WebGL samples a rasterized Canvas2D track with linear filtering. Recreate
    // those four texels analytically so the curved end stays soft under refraction.
    vec2 origin = vec2(lengthX + 80.0, 80.0);
    vec2 texel = (p + origin) / aa - 0.5;
    vec2 f = fract(texel);
    vec2 lo = p - f * aa;
    vec4 c = mix(mix(track(lo, lengthX, fill, aa), track(lo + vec2(aa, 0), lengthX, fill, aa), f.x),
                 mix(track(lo + vec2(0, aa), lengthX, fill, aa), track(lo + aa, lengthX, fill, aa), f.x), f.y);
    // Only clear mode leaves the world visible beyond the rail.
    return c.rgb + (1.0 - c.a) * (CLEAR?readScene((p - pixel) / aa):SURFACE);
}

// Framebuffer coordinates use the opposite Y axis from GUI coordinates.
vec3 readScene(vec2 offset) {
    vec2 size = vec2(textureSize(Sampler0, 0));
    return texture(Sampler0, (gl_FragCoord.xy + offset * vec2(1.0, -1.0)) / size).rgb;
}

// Fit to SwiftUI Clear on macOS 26.7.3 (GlassProbe --measure).
// At 40 px tall the first pixel samples 29.6 px inward, falling to
// 6.5 px at 6.5 px depth. The profile stops growing near 56 px tall.
float lensBend(float d, float halfSpan) {
    if (strongRefraction != 0) {
        // A broader fold makes lettering turn back under the glass while
        // keeping the slope flat at the centre of a capsule.
        float rim = clamp(1.0 + d / max(halfSpan, 0.001), 0.0, 1.0);
        return halfSpan * rim * rim * (2.0 + 0.6 * rim);
    }
    float t = clamp(1.0 + d / max(0.725 * halfSpan, 0.001), 0.0, 1.0);
    float t2 = t * t;
    float t4 = t2 * t2;
    return halfSpan * t2 * (1.004 + 0.227 * t2 + 0.485 * t4 * t4);
}

// Refract each frost tap along the rounded rectangle's normal. Measure
// thickness in GUI units so resizing the viewport cannot stretch the image.
vec2 panelOffset(vec2 q,vec2 extent,float radius,float d,float px) {
    vec2 corner=abs(q)-extent+radius;
    vec2 n=max(corner,vec2(0));
    if (dot(n,n)>0.0) n=normalize(n);
    else n=corner.x>corner.y?vec2(1,0):vec2(0,1);
    float width=min(14.0,min(extent.x,extent.y));
    return -sign(q)*n*px*style.z*lensBend(d,width);
}

// The reduced attachment covers a 4x4 pixel footprint, like the first frost mip.
vec3 reducedScene(vec2 offset) {
    return texture(Sampler1,(gl_FragCoord.xy+offset*vec2(1,-1))/vec2(textureSize(Sampler0,0))).rgb;
}

vec3 cardGlass(vec2 q,vec2 extent,float radius,float px,bool card) {
    float d=box(q,extent,radius);
    float sigma=card?1.5:5.125;
    if (!card) sigma*=1.0+0.15*pow(clamp(1.0-abs(d)/max(0.001,0.7*min(extent.x,extent.y)),0.0,1.0),1.3);
    vec3 sharp=readScene(panelOffset(q,extent,radius,d,px));
    vec3 sum=vec3(0);
    float total=0.0;
    for(int i=0;i<32;i++){
        float f=float(i)+0.5, a=f*2.39996323;
        float r=sqrt(f/32.0)*2.5;
        vec2 delta=r*sigma*vec2(cos(a),sin(a));
        vec2 t=q+delta;
        float td=box(t,extent,radius);
        if(td>0.0) continue;
        float weight=exp(-0.5*r*r);
        sum+=weight*reducedScene(delta*px+panelOffset(t,extent,radius,td,px));
        total+=weight;
    }
    vec3 tinted = mix(sharp, total > 0.0 ? sum / total : sharp, CLEAR_PANELS ? (card ? 0.35 : 0.28) : (card ? 1.0 : 0.89));
    tinted = max(vec3(0), mix(vec3(dot(tinted, vec3(0.2126, 0.7152, 0.0722))), tinted, CLEAR_PANELS ? 1.2 : 1.5));
    if (CLEAR_PANELS) return mix(tinted, vec3(1.0), style.y);
    if (DARK) return mix(tinted, card ? vec3(40.0/255.0) : vec3(0), card ? 0.62 : 0.60);
    return mix(tinted, vec3(1), card ? 0.85 : 0.60);
}

// Outside the screenshot the WebGL canvas shows the theme surface. Account for
// the filter footprint crossing the viewport instead of stretching the last texel.
vec3 reflectedScene(vec2 st) {
    vec2 edge = min(st, 1.0 - st) * vec2(textureSize(Sampler1, 0));
    vec2 coverage = clamp(edge + 0.5, 0.0, 1.0);
    return mix(SURFACE, texture(Sampler1, st).rgb, coverage.x * coverage.y);
}

vec3 surroundings(vec2 p, vec2 across) {
    vec2 stepUV = vec2(1.0, -1.0) / vec2(textureSize(Sampler0, 0));
    vec2 st = gl_FragCoord.xy / vec2(textureSize(Sampler0, 0)) + p * stepUV;
    return reflectedScene(st) * 0.4 + (reflectedScene(st + across * stepUV)
        + reflectedScene(st - across * stepUV)) * 0.3;
}

float stroke(vec2 p, vec2 a, vec2 b, float progress) {
    vec2 v = b-a;
    return length(p-a-v*clamp(dot(p-a,v)/dot(v,v),0.0,clamp(progress,0.0,1.0)));
}

vec4 control(vec2 p, bool check, float value, float aa) {
    vec3 blue = vec3(50,145,255)/255.0;
    vec3 green = (DARK ? vec3(48,209,88) : vec3(52,199,89))/255.0;
    float d = check ? box(p,vec2(50),30.0) : box(p,vec2(68.5,30),30.0);
    float a = clamp(0.5-d/aa,0.0,1.0);
    float t = clamp(value,0.0,1.0);
    if (!check) return vec4(mix(TRACK,green,t)*a,a);
    vec2 a0 = vec2(-27,2), b = vec2(-8,20), c = vec2(29,-20);
    float n = length(b-a0), m = length(c-b);
    float len = (n+m)*t;
    float line = stroke(p,a0,b,len/n);
    if (len>n) line = min(line,stroke(p,b,c,(len-n)/m));
    float mark = clamp(0.5+(6.5-line)/aa,0.0,1.0)*t;
    return vec4(mix(blue*t,vec3(1),mark),mix(0.055+0.945*t,1.0,mark))*a;
}

// drawAround sees the resting white selection before the lens replaces it.
// Approximate its mip footprint with a tent filter across the original pill.
float selectionCoverage(vec2 p, vec2 across, vec2 rest, float unit) {
    float radius = min(rest.x,rest.y);
    vec3 d = vec3(box(p,rest,radius),box(p+across,rest,radius),box(p-across,rest,radius));
    return dot(clamp(0.5-d*unit/24.0,0.0,1.0),vec3(0.4,0.3,0.3));
}

vec3 pageSample(vec2 offset, float lod) {
    vec2 uv = (gl_FragCoord.xy + offset * vec2(1,-1)) / vec2(textureSize(Sampler0,0));
    vec3 sharp = texture(Sampler0,uv).rgb;
    if (lod<=0.0) return sharp;
    vec2 stepUV = 0.5/vec2(textureSize(Sampler0,0));
    vec3 halfRes = (texture(Sampler0,uv+stepUV).rgb+texture(Sampler0,uv-stepUV).rgb
        +texture(Sampler0,uv+vec2(stepUV.x,-stepUV.y)).rgb+texture(Sampler0,uv+vec2(-stepUV.x,stepUV.y)).rgb)*0.25;
    return lod<1.0 ? mix(sharp,halfRes,lod) : mix(halfRes,texture(Sampler1,uv).rgb,lod-1.0);
}

// glass-gather.ts computes its displacement in CSS pixels (two per GUI unit).
vec4 gatherPage(float scale) {
    vec2 d = point * 2.0;
    float r = length(d);
    if (r >= 483.0) return vec4(0);
    vec2 direction = d / max(r,0.001);
    float pull = min(hit.x/360.0,1.0);
    float since = max(hit.x-360.0,0.0);
    float gather = smoothstep(0.0,1.0,pull)*pull*pow(max(0.0,1.0-since/220.0),2.0);
    float k = min(since/1100.0,1.0);
    float front = (1.0-0.92*pow(1.0-k,2.4))*483.0;
    float ring = pow(1.0-k,1.2)*smoothstep(0.0,140.0,since)*smoothstep(0.0,120.0,since);
    float nearFall = exp(-r/189.0);
    float u = (r-front)*sqrt(28.0)/241.5;
    float crest = exp(-u*u);
    float v = (u+2.6)/1.4;
    float within = 1.0-smoothstep(289.8,483.0,r);
    vec2 move = (d*gather*0.16*nearFall-direction*(crest*22.0-exp(-v*v)*8.0)*ring*0.7)*within;
    float b = (u*0.5+0.2)/0.9;
    float blur = (gather*28.0*nearFall*nearFall*smoothstep(48.0,140.4,r)+9.8*ring*exp(-b*b))*within;
    float shown = smoothstep(0.2,1.2,length(move)+blur);
    if (shown<=0.0) return vec4(0);
    vec3 rgb = vec3(0);
    float lod = clamp(log2(max(blur*scale/5.0,1.0)),0.0,2.0);
    if (blur<0.4) rgb = readScene(move*scale);
    else {
        for (int i=0;i<16;i++) {
            float a = float(i)*2.39996;
            rgb += pageSample((move+vec2(cos(a),sin(a))*sqrt(float(i)/16.0)*blur)*scale,lod)/16.0;
        }
    }
    float split = crest*ring*1.4*within;
    if (split>0.3) {
        rgb.r = pageSample((move+direction*split)*scale,lod).r;
        rgb.b = pageSample((move-direction*split)*scale,lod).b;
    }
    return vec4(rgb*shown,shown);
}

// Recover the white label mask from the track and the pre-widget scene.
float tabInk(vec2 offset, float px) {
    if (slider.y > 1.5 && abs(point.y + offset.y / px) > 6.5) return 0.0;
    vec2 uv = (gl_FragCoord.xy+offset*vec2(1,-1))/vec2(textureSize(Sampler0,0));
    vec3 scene=texture(Sampler2,uv).rgb;
    vec3 base = DARK ? mix(scene, vec3(1.0), 20.0 / 255.0) : slider.y > 1.5
        ? mix(scene, vec3(232.0,235.0,240.0) / 255.0, 184.0 / 255.0)
        : slider.y > 0.5 ? scene * 0.95 : mix(scene, vec3(1.0), 26.0 / 255.0);
    // Average the bitmap glyph over a pixel footprint before magnification.
    vec2 stepUV = 0.5/vec2(textureSize(Sampler0,0));
    vec3 label = (texture(Sampler0,uv+stepUV).rgb+texture(Sampler0,uv-stepUV).rgb
        +texture(Sampler0,uv+vec2(stepUV.x,-stepUV.y)).rgb+texture(Sampler0,uv+vec2(-stepUV.x,stepUV.y)).rgb)*0.25;
    if (slider.y > 0.5) {
        float denom = slider.y > 1.5 ? max(dot(base - vec3(0.09), vec3(1.0)) * 0.85, 0.35) : 1.5;
        return clamp(dot(base - label, vec3(1.0)) / denom, 0.0, 1.0);
    }
    return clamp(dot(label-base,vec3(1))/max(dot(vec3(1)-base,vec3(1)),0.12),0.0,1.0);
}

float dropShape(vec2 p,vec2 halfLens,float radius,vec3 drop) {
    float rect = box(p+vec2(drop.x,0),halfLens-vec2(drop.x,0),radius);
    if (drop.x<0.001) return rect;
    return melt(rect,length(p-vec2(drop.y,0))-halfLens.y,max(0.001,drop.z));
}

vec4 actionIcon() {
    vec2 p = point*3.0+12.0;
    float d;
    if (motion.x<0.25) {
        d = min(stroke(p,vec2(4,12),vec2(18,12),1.0),
            min(stroke(p,vec2(11,5),vec2(18,12),1.0),stroke(p,vec2(18,12),vec2(11,19),1.0)))-1.0;
    } else if (motion.x<0.75) {
        vec2 v=p-12.0;
        float a=motion.y*6.2831853;
        vec2 end=vec2(cos(a-1.25664),sin(a-1.25664));
        float angle=mod(atan(v.y,v.x)-a,6.2831853);
        d = (angle<5.02655 ? abs(length(v)-9.0) :
            min(length(v-9.0*end),length(v-9.0*vec2(cos(a),sin(a)))))-1.25;
    } else {
        float len = motion.y*25.0;
        if (len<=0.0) return vec4(0);
        vec2 joint=vec2(10.5,18.75);
        d=stroke(p,vec2(4.5,12.75),joint,min(len/8.48528,1.0));
        if (len>8.48528) d=min(d,stroke(p,joint,vec2(19.5,5.25),min((len-8.48528)/16.225,1.0)));
        d-=1.25;
    }
    return vec4(vec3(mix(0.09,1.0,motion.z)),1.0)*motion.a*clamp(0.5-d/fwidth(p.x),0.0,1.0);
}

void main() {
    if (slider.x == -13.0) { fragColor=actionIcon(); return; }
    if (slider.x == -14.0) {
        bool label = motion.x > 0.5;
        float pixel = fwidth(point.x);
        float boundary=box(point,halfSize,min(hit.y,min(halfSize.x,halfSize.y)));
        if (boundary>=0.0) {
            if (hit.y<=0.0 || any(greaterThan(abs(point),halfSize))) discard;
            fragColor=vec4(texture(Sampler2,gl_FragCoord.xy/vec2(textureSize(Sampler2,0))).rgb,1);
            return;
        }
        if (hit.x<0.25) discard;
        // A label's 8-unit padding crosses the button rim. Keep both the
        // sampled area and the blend inside it so the rim stays continuous.
        float coverage = label ? smoothstep(4.0,8.0,-boundary) : smoothstep(0.0,1.0,-boundary);
        if (coverage==0.0) discard;
        float sigma=hit.x/pixel;
        vec3 c=vec3(0);
        for (int i=0;i<64;i++) {
            float a=float(i)*2.39996;
            float r=sqrt(-2.0*log(1.0-(float(i)+0.5)/64.0));
            vec2 sampleOffset=vec2(cos(a),sin(a))*sigma*r;
            if (label) {
                vec2 limit = halfSize - 5.0;
                sampleOffset = (clamp(point + sampleOffset*pixel,-limit,limit)-point)/pixel;
            } else if (hit.y>0.0 && box(point+sampleOffset*pixel,halfSize,hit.y)>-1.0)
                sampleOffset=vec2(0);
            c+=readScene(sampleOffset);
        }
        fragColor=vec4(c/64.0,1)*coverage;
        return;
    }
    bool popup = slider.x==-17.0;
    bool badge = slider.x==-15.0;
    bool textLens = slider.x==-24.0;
    bool field = slider.x<=-21.0 && slider.x>-23.0;
    bool action = field || (slider.x<=-11.0 && slider.x>-13.0);
    if (slider.x == -20.0) {
        float radius = halfSize.y;
        float span = max(0.0, 2.0*(halfSize.x-radius));
        float x = point.x+span*0.5;
        float at = clamp(x,0.0,span);
        float bell = (at-hit.x)/10.8;
        float rise = span>0.5 ? hit.y*exp(-bell*bell) : 0.0;
        float d = length(vec2(x-at,point.y*radius/(radius+rise)))-radius;
        float mask = clamp(0.5-d/max(fwidth(d),0.0001),0.0,1.0);
        fragColor = vec4(vec3(motion.x),1.0)*mask*motion.a;
        return;
    }
    if (slider.x == -8.0) {
        // GlassSlideToConfirm: the delayed tail and the leading disc share a pinched waist.
        float x = point.x+halfSize.x-10.0;
        float b = max(0.0,hit.x), a = max(0.0,hit.y), gap = b-a;
        float end = max(a,b);
        float at = clamp(x,0.0,end);
        float bell = (at-b)/10.8;
        float rise = motion.x*exp(-bell*bell);
        if (gap>0.25 && at>a) {
            // Invert the x of a cubic with both control points at the midpoint.
            float u = (at-a)/gap;
            for (int i=0;i<3;i++) u -= (u*(1.5-1.5*u+u*u)-(at-a)/gap)/(1.5-3.0*u+3.0*u*u);
            float v = 1.0-u;
            rise = motion.x*(v*v*v*exp(-gap*gap/116.64)+u*u*u)-3.0*u*v*min(0.2*gap,5.92);
        }
        float d = length(vec2(x-at,point.y*8.0/(8.0+rise)))-8.0;
        float mask = clamp(0.5-d/max(fwidth(d),0.0001),0.0,1.0);
        fragColor = vec4(vec3(50,145,255)/255.0,1.0)*mask*motion.a;
        return;
    }
    if (slider.x == -19.0) {
        // The heading's circle and plus fade as one SVG, with an empty centre.
        float ring=abs(length(point)-70.0/12.0);
        float crossLine=min(stroke(point,vec2(-7.0/3.0,0),vec2(7.0/3.0,0),1.0),
                            stroke(point,vec2(0,-7.0/3.0),vec2(0,7.0/3.0),1.0));
        float a=clamp(0.5+(0.4375-min(ring,crossLine))/fwidth(point.x),0.0,1.0)*motion.a;
        fragColor=vec4(vec3(DARK?1.0:0.09),1.0)*a;
        return;
    }
    if (slider.x == -18.0) {
        // GlassAccordion keeps the original 28 CSS px corners as the pill becomes a card.
        vec2 q=point*hit/halfSize;
        float d=box(q,hit,min(14.0,min(hit.x,hit.y)));
        float pixel=fwidth(q.x);
        float coverage=clamp(0.5-d/pixel,0.0,1.0);
        float outline=clamp(0.5-(d+0.15)/pixel,0.0,1.0);
        float shadow=style.w*0.05*(1.0-smoothstep(-1.5,2.5,box(q-vec2(0,0.5),hit,14.0)));
        if (d>2.0) discard;
        // Read the parent panel after it has been drawn, before the labels.
        vec3 face=cardGlass(q,hit,min(14.0,min(hit.x,hit.y)),1.0/pixel,false);
        face=mix(face,vec3(DARK?1.0:0.0),(DARK?0.79:0.08)*(coverage-outline));
        fragColor=mix(vec4(0,0,0,shadow),vec4(face,1),coverage)*motion.a;
        return;
    }
    if (slider.x == -7.0) {
        float d = box(point,halfSize,min(halfSize.x,halfSize.y));
        float a = clamp(0.5-d/max(fwidth(d),0.0001),0.0,1.0)*motion.a;
        fragColor = vec4(motion.rgb,1.0)*a;
        return;
    }
    bool tab = slider.x == -10.0;
    bool confirm = slider.x == -5.0;
    bool capsule = slider.x == -25.0;
    bool tabBarLens = slider.x == -26.0;
    bool lens = confirm || tab || tabBarLens;
    bool pane = slider.x == -6.0 || slider.x == -16.0;
    bool isSlider = slider.x >= 0.0;
    bool check = slider.x == -4.0;
    bool toggle = slider.x == -3.0;
    bool controlLens = check || toggle;
    float px = 1.0 / length(vec2(dFdx(point.x), dFdy(point.x)));
    float p = popup ? 0.0 : clamp(motion.x, -0.12, 1.15);
    float pc = clamp(p, 0.0, 1.0);
    float clear = isSlider || toggle || lens ? pc : 1.0;
    // GlassLayer scales the canvas with the host. The lens dimensions already
    // include that growth, but its bevel, flash and pointer light use canvas units.
    float grow = popup ? 1.0 : flash.w;
    float unit = halfSize.y / (isSlider ? 80.0 : toggle ? 30.0 : check ? 50.0 : 60.0);
    if (slider.x == -9.0) { fragColor = gatherPage(px*0.5); return; }
    // The optical unit comes from the resting 16 GUI unit disc, even during stretch.
    if (confirm) unit=16.0/80.0;
    if (field) unit=min(halfSize.y,12.0)/60.0;
    if (badge) unit=halfSize.y/40.0;
    if (tab) unit = 0.2*max(0.02,motion.y);
    if (tabBarLens) unit = min(halfSize.y, 21.0) / 60.0;
    float optics = lens || badge ? 0.9 : toggle ? 51.0*1.55/120.0 : check ? 1.18 : 1.0;
    float devicePx = 1.0 / (unit * px);
    vec2 extent = halfSize / unit;
    vec2 center = vec2(0.0);
    vec2 q = point;
    vec2 stretch = vec2(1.0);
    vec2 halfLens;
    float radius;
    vec4 base = vec4(0.0);
    if (lens || pane || popup || badge) {
        halfLens = extent;
        radius = min(extent.x,extent.y);
        if (pane) radius = min(radius,hit.x/unit);
    } else if (controlLens) {
        halfLens = check ? vec2(60.0*(1.0+0.18*p)) : vec2(40.5,25.5)*(1.0+0.55*p);
        radius = check ? halfLens.y*0.6 : min(mix(25.5,999.0,pc),halfLens.y-1.0);
        if (toggle) center.x = 47.0*(slider.y-0.5);
        base = control(q/unit,check,slider.y,devicePx);
    } else if (isSlider) {
        q.y -= 0.5 * halfSize.y;
        halfLens = mix(vec2(66,34), vec2(122.5,60), p);
        radius = min(mix(34.0, 126.0, pc), halfLens.y - 1.0);
        float inset = halfLens.x * (1.0 - 0.44 * pc);
        float limit = max(extent.x - inset, 0.0);
        center.x = clamp((2.0 * slider.x - 1.0) * extent.x - 22.0 * pc, -limit, limit);
        stretch += abs(slider.y) * vec2(1.0, -0.45);
        base = track(q / unit, extent.x, slider.x, devicePx);
    } else {
        float btnSx = textLens ? max(hit.x, 0.5) : (slider.x <= -2.0 ? 1.0 : -slider.x);
        float pressGrow = capsule ? 0.022 : min(0.08, 3.0 / halfSize.x);
        halfLens = (extent * (1.0 + pressGrow * p) + 9.6 * motion.yz) * vec2(btnSx, slider.y);
        halfLens /= grow;
        unit *= grow;
        devicePx /= grow;
        radius = min(halfLens.x, halfLens.y) - 0.25 * grow / unit;
        if (field) radius=min(radius,12.0/unit);
        if (slider.x <= -2.0 && !action && !badge && !textLens && !capsule) radius = min(radius, 9.0/unit);
    }

    vec2 local = (q / unit - center) / stretch;
    float dist = box(local, halfLens, radius);
    float dx = box(local + vec2(1.25, 0), halfLens, radius);
    float dy = box(local + vec2(0, 1.25), halfLens, radius);
    vec3 drop = vec3(0);
    if (action) {
        float t = clamp((field?-21.0:-11.0)-slider.x,0.0,1.06);
        float k = (1.0+min(0.08,3.0/halfSize.x)*p)/grow;
        float pull = 75.0*t*k;
        float dropX = (extent.x-60.0)*k + 9.6/grow*mix(motion.y-motion.z,motion.y*0.5,smoothstep(0.0,0.15,t));
        float bridge = 40.8*smoothstep(0.0,0.15,t)*(1.0-smoothstep(0.8,1.0,t));
        float dip = length(vec2(halfLens.y,pull))-halfLens.y;
        drop = vec3(min(pull,max(0.0,halfLens.x-radius)),dropX,min(bridge,4.0*dip));
        dist = dropShape(local,halfLens,radius,drop);
        dx = dropShape(local+vec2(1.25,0),halfLens,radius,drop);
        dy = dropShape(local+vec2(0,1.25),halfLens,radius,drop);
    }
    float cardWeight=1.0-motion.y;
    float panelShadow=0.0;
    if (popup) {
        float b=motion.x;
        vec2 panel=vec2(flash.w,slider.y);
        float r=min(16.0*motion.z,min(panel.x,panel.y));
        float small=1.0-smoothstep(2.0,2.4,halfSize.x/halfSize.y);
        float outBy=abs(hit.y)+panel.y-halfSize.y;
        float k=max(0.025,mix(25.0,7.0,small)*b*smoothstep(0.0,45.0,outBy));
        float neck=max(halfSize.x*(0.4+0.8*b),small*halfSize.y*(1.2+1.2*b));
        float hold=b*smoothstep(0.0,0.6,flash.z);
        vec2 anchor=halfSize+vec2(-0.75,0.5)*hold+vec2(1.6,-1.0)*motion.y;
        vec2 sag=vec2(0,sign(hit.y)*3.0*hold);
        dist=popupDistance(q,sag,anchor,panel,r,k,neck,small)/unit;
        dx=popupDistance(q+vec2(1.25*unit,0),sag,anchor,panel,r,k,neck,small)/unit;
        dy=popupDistance(q+vec2(0,1.25*unit),sag,anchor,panel,r,k,neck,small)/unit;
        float panelD=box(q-hit,panel,r);
        cardWeight=smoothstep(-2.0,2.0,box(q-sag,anchor,min(anchor.x,anchor.y))-panelD);
        panelShadow=0.20*(1.0-smoothstep(-8.0,23.0,box(q-hit-vec2(0,7),panel,r)));
    }
    float mine = dist;
    vec2 sharedLight = vec2(0);
    float own = 1.0;
    bool covered = false;
    if (row >= 0) for (int i = 0; i < 4; ++i) {
        vec4 shape = texelFetch(Sampler2, ivec2(i*4+1,row), 0);
        if (shape.y < 0.025) break;
        vec4 n = texelFetch(Sampler2, ivec2(i*4,row), 0);
        vec2 at = q - n.xy;
        float d = box(at,n.zw,shape.x);
        float side = mine * unit - d;
        // Split the union at equal distance, so a translucent bridge is shaded once.
        if (side > 0.0 || (side == 0.0 && (n.x > 0.0 || (n.x == 0.0 && n.y > 0.0)))) covered = true;
        dist = melt(dist, d/unit, shape.y/unit);
        dx = melt(dx, box(at+vec2(1.25*unit,0),n.zw,shape.x)/unit,shape.y/unit);
        dy = melt(dy, box(at+vec2(0,1.25*unit),n.zw,shape.x)/unit,shape.y/unit);
        float join = shape.z * exp(min(side,0.0) / (halfLens.y*unit));
        float t = clamp(0.5 + side/shape.y,0.0,1.0) * (1.0-join);
        own -= t;
        vec4 g = texelFetch(Sampler2, ivec2(i*4+2,row), 0);
        vec4 l = texelFetch(Sampler2, ivec2(i*4+3,row), 0);
        vec2 gd = (at-g.xy)/g.z;
        sharedLight += (t+join) * vec2(g.w*exp(-dot(gd,gd)), l.w*max(0.0,1.0-length(at-l.xy)/l.z));
    }
    float aa = max(fwidth(dist), 0.0001);
    if (covered) discard;
    float mask = 1.0 - smoothstep(-aa, aa, dist);
    float ny = local.y / halfLens.y;
    float nx = local.x / halfLens.x;
    float off = mix(11.0, 22.0, pc)*optics;
    float soft = mix(20.4, 34.0, pc)*optics;
    float tight = 1.0 - smoothstep(-6.0, soft, dropShape(local - vec2(0, off), halfLens, radius,drop));
    float ambient = 1.0 - smoothstep(-10.0, soft * 1.5, dropShape(local - vec2(0, off * 1.6), halfLens, radius,drop));
    float fade = smoothstep(-0.1, 0.9, ny) * 0.92 + 0.08;
    float shadow = (tight + ambient) * mix(0.066, 0.12, pc) * fade * smoothstep(-4.0, 14.0, dist);
    // GlassTabBar drops this pass once the lens lands. Every term must reach the
    // untouched framebuffer at pc == 0, or its removal shows as a pop.
    if (tabBarLens) shadow *= pc;
    if (pane) {
        float softEdge = box(q-vec2(0,7),halfSize,min(hit.x,min(halfSize.x,halfSize.y)));
        float ambientCard = 0.20*(1.0-smoothstep(-8.0,23.0,softEdge));
        // Fade the penumbra inside the quad padding, including on short input fields.
        vec2 margin=halfSize+halfSize.y*vec2(1.0,1.5)-abs(point);
        float falloff=smoothstep(0.0,halfSize.y,margin.x)*smoothstep(0.0,1.5*halfSize.y,margin.y);
        shadow = mix(shadow,ambientCard*falloff,1.0-motion.y);
    }
    if (popup) shadow=max(shadow,panelShadow*smoothstep(0.0,24.0,abs(hit.y)+slider.y-halfSize.y));
    if (badge) {
        float sd=box(local-vec2(0,10.8),halfLens,radius);
        shadow=0.1*(1.0-smoothstep(-6.0,27.0,sd))*fade;
    }
    float keep = dim(1.0 - style.w*shadow);
    vec4 outside = vec4(base.rgb * keep, 1.0 - (1.0 - base.a) * keep);
    if (pointer.x == -32768.0 && pointer.y == 1.0) {
        float ring = 1.0 - smoothstep(0.5 - 0.5 / px, 0.5 + 0.5 / px, abs(dist * unit - 1.25));
        outside = mix(outside, vec4(0.196, 0.569, 1.0, 1.0), ring);
    }
    if (mask <= 0.0) {
        if (textLens) discard;
        fragColor = outside * motion.a;
        return;
    }

    float bevel = textLens ? 36.0 : mix(lens || badge ? 33.6 : isSlider ? 28.56 : toggle ? 21.42 : 50.4, 62.0*optics, pc);
    float h = lensHeight(dist, bevel);
    vec2 grad = (vec2(lensHeight(dx, bevel), lensHeight(dy, bevel)) - h) / 1.25;
    vec3 normal = normalize(vec3(-grad * 42.0, 1.0));
    vec2 dir = normalize(vec2(dx, dy) - dist + 1e-6);
    float edge = 1.0 - smoothstep(0.0, bevel * 0.35, -dist);
    float halfSpan = min(14.0 / unit, min(halfLens.x, halfLens.y));
    vec2 bend = -dir * lensBend(dist, halfSpan) * style.z;
    bend *= mix(tabBarLens ? 0.0 : 0.06, 1.0, clear);
    // Keep the wider fold from splitting thin lettering into RGB stripes.
    vec2 split = bend * (strongRefraction != 0 ? 0.012 : 0.042) * clear;
    vec3 glass;
    if (textLens) {
        // Subtle horizontal refraction and chromatic dispersion only at the left/right edges
        // where overflowing button labels scroll in and out of the glass capsule.
        if (style.z <= 0.001) discard;
        float sideSpan = max(halfLens.y * 1.2, 1.0);
        float sideDist = max(halfLens.x - abs(local.x), 0.0);
        float sideT = clamp(1.0 - sideDist / sideSpan, 0.0, 1.0);
        float sideZone = smoothstep(0.0, 1.0, sideT * sideT);
        float alpha = mask * sideZone * clamp(hit.y, 0.0, 1.0) * min(style.z, 1.0) * motion.a;
        if (alpha <= 0.002) discard;
        vec2 horizBend = vec2(bend.x * 0.65, bend.y * 0.15);
        vec2 at = horizBend / devicePx;
        vec2 dispersion = vec2(horizBend.x * 0.14, 0.0) / devicePx;
        vec2 blur = vec2(1.4 * sideZone / devicePx, 0.0);
        vec3 refracted = vec3(0.0);
        for (int i = -1; i <= 1; i++) {
            vec2 uv = at + float(i) * blur;
            refracted += vec3(readScene(uv + dispersion).r, readScene(uv).g, readScene(uv - dispersion).b) / 3.0;
        }
        fragColor = vec4(clamp(refracted, 0.0, 1.0) * alpha, alpha);
        return;
    }
    if (tab) {
        vec2 at = bend + local/(1.0+0.12*pc*h)-local;
        vec3 ink = vec3(tabInk((at+split)/devicePx, px),tabInk(at/devicePx, px),tabInk((at-split)/devicePx, px));
        // paintOptions includes the root's 5% black track under the labels.
        vec2 uv=gl_FragCoord.xy/vec2(textureSize(Sampler2,0));
        vec2 stepUV=vec2(1,-1)/vec2(textureSize(Sampler2,0))/devicePx;
        vec3 bed=vec3(texture(Sampler2,uv+(at+split)*stepUV).r,
                      texture(Sampler2,uv+at*stepUV).g,texture(Sampler2,uv+(at-split)*stepUV).b);
        vec3 trackBed = CLEAR ? (slider.y > 0.5 ? bed * 0.95 : mix(bed, vec3(1.0), 26.0 / 255.0))
            : DARK ? mix(SURFACE, vec3(1.0), 0.08)
            : slider.y > 1.5 ? mix(bed, mix(bed, vec3(232.0,235.0,240.0) / 255.0, 184.0 / 255.0),
                1.0 - smoothstep(8.5, 10.0, abs(point.y + at.y * unit))) : vec3(0.95);
        glass=mix(trackBed,slider.y>0.5?vec3(0.09):vec3(1),ink);
    } else if (tabBarLens) {
        vec2 at = (local / (1.0 + 0.14 * pc * h) - local + bend) / devicePx;
        vec2 dispersion = split * 1.15 / devicePx;
        glass = vec3(readScene(at + dispersion).r, readScene(at).g, readScene(at - dispersion).b);
    } else if (confirm) {
        vec2 at = (local/(1.0+0.12*pc*h)-local+bend)/devicePx;
        vec2 dispersion=split/devicePx;
        float blur=mix(4.0,mix(0.35,2.2,pow(edge,1.3)),pc)/devicePx;
        vec2 across=vec2(-dir.y,dir.x)*blur;
        glass=vec3(0);
        for (int i=-1;i<=1;i++) {
            vec2 uv=at+float(i)*across;
            glass+=vec3(readScene(uv+dispersion).r,readScene(uv).g,readScene(uv-dispersion).b)/3.0;
        }
    } else if (controlLens) {
        // Refracting the check itself repeats its strokes around the cap.
        vec4 under = check ? base : control(q/unit+bend,false,slider.y,devicePx);
        glass = under.rgb + (1.0-under.a)*readScene(bend/devicePx);
    } else if (isSlider) {
        vec2 at = center + local + bend - vec2(slider.y * 60.0, 0);
        glass = vec3(trackGlass(at + split, q / unit, extent.x, slider.x, devicePx).r,
                     trackGlass(at, q / unit, extent.x, slider.x, devicePx).g,
                     trackGlass(at - split, q / unit, extent.x, slider.x, devicePx).b);
    } else {
        glass = vec3(readScene((bend + split) / devicePx).r, readScene(bend / devicePx).g,
                     readScene((bend - split) / devicePx).b);
    }

    if (field) {
        // Keep clear inputs transparent while retaining the existing frosted field in themed modes.
        vec3 blurred = vec3(0);
        vec2 uv = bend / devicePx;
        float sigma = 1.75 * px;
        for (int i = 0; i < 16; i++) {
            float f = (float(i) + 0.5) / 16.0;
            float a = float(i) * 2.39996323;
            blurred += reducedScene(uv + sigma * sqrt(-2.0 * log(1.0 - f)) * vec2(cos(a), sin(a))) / 16.0;
        }
        blurred = max(vec3(0), mix(vec3(dot(blurred, vec3(0.2126, 0.7152, 0.0722))), blurred, 2.0));
        glass = CLEAR ? mix(glass, blurred, 0.25) : blurred;
    }
    if (badge) {
        vec2 at=(bend+local/(1.0+0.1*h)-local)/devicePx;
        vec2 dispersion=bend*0.12/devicePx;
        vec2 blur=vec2(2.2*edge/devicePx,0);
        glass=vec3(0);
        for (int i=-1;i<=1;i++) {
            vec2 uv=at+float(i)*blur;
            glass+=vec3(readScene(uv+dispersion).r,readScene(uv).g,readScene(uv-dispersion).b)/3.0;
        }
    }
    float top = (1.0 - smoothstep(-0.05, 0.75, ny)) * (1.0 - nx * 0.12) * 0.18 * clear + (tabBarLens ? 0.02 * clear : 0.02);
    glass *= pow(1.0 - vec3(1.0, 1.0, 0.72) * top, vec3(1.0 / 2.2));
    if (field) glass = mix(glass, vec3(DARK ? 0.0 : 1.0), CLEAR ? style.y : 0.74);
    else if (!isSlider && !controlLens && !lens && !badge) glass = mix(glass, vec3(DARK?0.0:1.0), style.y);
    else if (tabBarLens) glass = mix(glass, vec3(1.0), (DARK ? 0.08 : 0.05) * clear);
    else if (DARK && tab) glass=mix(vec3(64.0/255.0),glass,clear);
    else if (CLEAR && tab) glass=mix(mix(glass,vec3(1.0),style.y),glass,clear);
    else glass = mix(mix(vec3(1), vec3(233,235,239) / 255.0, pow(1.0 - h, 1.6)), glass, clear);

    float up = max(-dir.y, 0.0), down = max(dir.y, 0.0);
    float left = max(-dir.x, 0.0), right = max(dir.x, 0.0);
    float innerBand = smoothstep(bevel * -0.19, bevel * -0.024, dist) * clear;
    glass *= dim(1.0 - innerBand * (up + left * 0.6 + right * 0.3 + down * 0.15) * 0.22);
    glass *= dim(1.0 - smoothstep(bevel * -0.73, bevel * -0.13, dist) * left * 0.2 * clear);
    float hx = (dist + bevel * 0.45) / (bevel * 0.26);
    glass *= dim(1.0 - exp(-hx * hx) * (right * 0.9 + up * 0.5 + left * 0.4 + down * 0.3) * 0.15 * clear);

    vec2 light = (pointer + q - point) / unit - center;
    float lean = pointer.x > -32768.0 ? 0.4 : 0.0;
    float lightCos = dot(dir, length(light) > 0.5 ? normalize(light) : vec2(0,-1));
    float facing = max(lightCos, 0.0), away = max(-lightCos, 0.0);
    float rimW = max(devicePx * 1.1, 1.0);
    float line = 1.0 - smoothstep(0.0, rimW * 1.6, abs(dist + rimW * 1.8));
    float fall = exp(-local.y * local.y / 900.0);
    float studio = right * right * fall * 0.9 + down * down * 0.2 + left * left * 0.55;
    float rim = mix(studio, facing * facing * 0.9 + away * away * 0.55, lean);
    float fresnel = pow(clamp(1.0 - normal.z, 0.0, 1.0), 6.0);
    float shine = line * rim * 0.55 * mix(tabBarLens ? 0.0 : 0.04, 1.0, clear) + fresnel * mix(right, facing, lean) * 0.02 * (tabBarLens ? clear : 1.0);
    if (capsule) shine += line * (0.12 + 0.16 * up);
    float back = mix(left, away, lean);
    if (isSlider || controlLens) {
        vec3 bounce = mix(vec3(1.2,0.95,0.78), vec3(0.82,0.9,1.08), smoothstep(-0.5,0.1,nx));
        glass += mix(mix(vec3(1.0), bounce, down * 0.6), vec3(0.12,0.6,1.2), back * 0.85) * shine;
    } else {
        float reach = clamp(halfSize.y * 1.1, 12.0, 48.0) * grow / unit;
        if (tab) reach = 12.0/unit;
        float into = clamp(-dist / (0.58 * min(min(halfLens.x, halfLens.y), reach)), 0.0, 1.0);
        if (into < 1.0 || shine > 0.0) {
            vec2 rimAt = -dir * dist;
            vec2 across = vec2(-dir.y, dir.x) * reach * 0.7 / devicePx;
            vec3 seen = vec3(0), under = vec3(0);
            for (int i = 0; i < 3; ++i) {
                float weight = i == 0 ? 0.25 : (i == 1 ? 0.35 : 0.4);
                float ahead = reach * (1.0 - into) * (0.4 + 0.3 * float(i));
                vec2 above = rimAt + dir * ahead;
                vec2 below = rimAt - dir * min(ahead, halfLens.y);
                vec3 outerPatch = surroundings(above/devicePx, across);
                vec3 innerPatch = surroundings(below/devicePx, across);
                if (tab && motion.z>0.0) {
                    vec2 rest = halfLens / vec2(1.0+0.24*p,1.0+0.56*p);
                    outerPatch = mix(outerPatch,vec3(1),motion.z*selectionCoverage(local+above,across*devicePx,rest,unit));
                    innerPatch = mix(innerPatch,vec3(1),motion.z*selectionCoverage(local+below,across*devicePx,rest,unit));
                }
                seen += weight * outerPatch;
                under += weight * innerPatch;
            }
            float peak = max(max(seen.r, seen.g), seen.b);
            vec3 bounce = mix(vec3(1), seen / max(peak, 0.001), smoothstep(0.08, 0.5, peak));
            glass += mix(mix(vec3(1), bounce, down * 0.6), bounce * 0.6, back * 0.85) * shine;
            vec3 delta = abs(under - SURFACE);
            under = mix(SURFACE, under, smoothstep(0.08, 0.24, max(max(delta.r, delta.g), delta.b)));
            vec3 diff = (seen - under) * 1.8;
            float much = max(max(abs(diff.r), abs(diff.g)), abs(diff.b));
            vec3 hue = diff / max(much, 0.0001);
            float band = (1.0 - into) * 0.7 * smoothstep(0.0, rimW * 1.8, -dist);
            float mirror = max(line, band) * min(much, 1.0) * ((tab || tabBarLens) ? pc : 1.0);
            glass *= 1.0 - max(-hue, 0.0) * mirror * 0.65;
            glass += max(clamp(under + hue, 0.0, 1.0) - glass, 0.0) * mirror;
        }
    }
    vec2 fromHit = q - center * unit - (tab ? vec2(0) : hit);
    if (!isSlider && (flash.y > 0.0 || sharedLight.x > 0.0)) {
        float wide = smoothstep(2.0, 2.4, halfSize.x / halfSize.y);
        float reach = mix(0.7 + 0.7 * flash.z, 1.65 + 3.0 * flash.z, wide);
        float spanGlow = tab ? 20.0*(1.65+3.0*flash.z) : 2.0*halfSize.y*reach*grow;
        vec2 delta = fromHit / spanGlow;
        float glow = 3.55 * flash.y * exp(-dot(delta, delta)) * max(own,0.0) + sharedLight.x;
        float luma = max(dot(glass, vec3(0.2126, 0.7152, 0.0722)), 0.0001);
        glass *= pow(luma, 1.0 / (1.0 + glow)) / luma;
    }
    float span = clamp(1.8 * max(halfLens.x, halfLens.y) * unit / grow, 18.0, 90.0);
    vec2 fromLight = (q - center * unit) / grow - hit;
    glass = mix(glass, vec3(1), min(1.0, sharedLight.y + max(own,0.0) * 0.30 * flash.x * max(1.0 - length(fromLight) / span, 0.0)));
    glass += vec3(1.0,0.92,0.86) * smoothstep(0.72, 0.98, 1.0 - h) * down * 0.08 * clear;
    if (tab) {
        glass = mix(glass, vec3(slider.y > 0.5 ? 0.09 : 1.0), tabInk(vec2(0), px) * (1.0 - pc));
    } else if (confirm) {
        if (motion.y>0.5) {
            // Draw the original 24-unit chevron/check stroke in the moving lens.
            vec2 mark = point*3.0+12.0;
            vec2 a = mix(vec2(9.5,5.5),vec2(4.5,12.75),motion.z);
            vec2 b = mix(vec2(16,12),vec2(10.5,18.75),motion.z);
            vec2 c = mix(vec2(9.5,18.5),vec2(19.5,5.25),motion.z);
            float d = min(stroke(mark,a,b,1.0),stroke(mark,b,c,1.0));
            float ink = clamp(0.5+(1.25-d)*px/3.0,0.0,1.0);
            glass = mix(glass,vec3(mix(0.09,1.0,pc)),ink);
        }
    }
    if ((pane || popup) && cardWeight>0.0) {
        vec2 size=popup?vec2(flash.w,slider.y):halfSize;
        float r=min(popup?16.0*motion.z:hit.x,min(size.x,size.y));
        bool card=!popup && motion.z>0.5;
        vec3 frosted=cardGlass(popup?q-hit:q,size,r,px,card);
        // The dark surfaces have a white hairline, especially visible over dark pages.
        if (DARK) {
            float inset=(card?0.475:0.15)*px;
            float inside=clamp(0.5-dist*unit*px-inset,0.0,1.0);
            float rimCoverage=max(0.0,mask-inside)/max(mask,0.0001);
            frosted=mix(frosted,vec3(1),rimCoverage*(card?0.45:0.79));
        }
        glass=mix(glass,frosted,cardWeight);
    }
    fragColor = mix(outside, vec4(clamp(glass, 0.0, 1.0), 1.0), mask) * motion.a;
}
