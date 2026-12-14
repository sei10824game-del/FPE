"""Connected elastic arms reach the exact fixed pincer lanes used by the server."""
import math


def sub(a,b): return tuple(x-y for x,y in zip(a,b))
def length(v): return math.sqrt(sum(x*x for x in v))
def unit(v): return tuple(x/length(v) for x in v)
def dot(a,b): return sum(x*y for x,y in zip(a,b))
def transform(m,v): return tuple(dot(row,v) for row in m)
def transpose(m): return tuple(zip(*m))


def align(a,b):
    a,b=unit(a),unit(b)
    v=(a[1]*b[2]-a[2]*b[1],a[2]*b[0]-a[0]*b[2],a[0]*b[1]-a[1]*b[0])
    c=dot(a,b)
    if c < -.999999:
        axis=unit((0,-a[2],a[1]) if abs(a[0])<.9 else (-a[1],a[0],0))
        return tuple(tuple(2*axis[i]*axis[j]-(1 if i==j else 0) for j in range(3)) for i in range(3))
    k=((0,-v[2],v[1]),(v[2],0,-v[0]),(-v[1],v[0],0))
    return tuple(tuple((1 if i==j else 0)+k[i][j]+sum(k[i][q]*k[q][j] for q in range(3))/(1+c) for j in range(3)) for i in range(3))


def euler(r):
    y=math.asin(max(-1,min(1,-r[2][0])))
    return tuple(math.degrees(v) for v in (math.atan2(r[2][1],r[2][2]),y,math.atan2(r[1][0],r[0][0])))


def author_pincer(m,phase):
    tracks={}
    def key(b,c,t,v):tracks.setdefault(b,{}).setdefault(c,[]).append((t/20,*v))
    count=3 if phase==3 else 2 if phase==2 else 1
    for rank in range(count):
        for side,sign in [('r',1),('l',-1)]:
            tag=f'{rank}_{side}';arm,fore,hand=('arm_'+tag,'fore_'+tag,'hand_'+tag)
            a,b,c=[m.groups[n]['origin'] for n in (arm,fore,hand)]
            upper,lower=sub(b,a),sub(c,b)
            for t in (0,8,19,20,24,27,28,34,39,40,46,60):
                active=(rank==0 and t in ((20,) if sign==1 else (28,))) or (rank==1 and t==40)
                prepared=rank==0 and 8<=t<=34 or rank==1 and 30<=t<=46
                if active or prepared:
                    lateral=sign*(2.3 if rank==0 else .5)*16
                    elbow=(lateral,16,-.6*16)
                    target=(sign*2.3*16 if rank==0 else 0,16,-(5.6 if active else 1.1)*16)
                    r1=align(upper,sub(elbow,a));s1=length(sub(elbow,a))/length(upper)
                    r2=align(lower,transform(transpose(r1),sub(target,elbow)));s2=length(sub(target,elbow))/(length(lower)*s1)
                    key(arm,'rotation',t,euler(r1));key(arm,'scale',t,(s1,)*3)
                    key(fore,'rotation',t,euler(r2));key(fore,'scale',t,(s2,)*3)
                    key(hand,'scale',t,(1/(s1*s2),)*3)
                else:
                    for bone in (arm,fore):key(bone,'rotation',t,(0,0,0));key(bone,'scale',t,(1,1,1))
                    key(hand,'scale',t,(1,1,1))
    key('head','rotation',0,(0,0,0));key('head','rotation',12,(-5,0,-5));key('head','rotation',40,(8,0,0));key('head','rotation',60,(0,0,0))
    m.anim('pincer_corridor',3,tracks)
    for animator in m.anims[-1]['animators'].values():
        for frame in animator['keyframes']:frame['interpolation']='linear'
