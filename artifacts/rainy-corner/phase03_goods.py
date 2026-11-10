# 第三阶段：重复商品使用共享网格，构成充实但轻量的室内陈列。
random.seed(47)
colors=[M['red'],M['teal'],M['yellow'],M['blue'],M['cream'],M['pink']]
for shelf,x in enumerate([-1.8,.2,2.2]):
    for level,z in enumerate([.92,1.48,2.04]):
        for row in range(4):
            for side in [-1,1]:
                mat=colors[(shelf+level+row+(side+1))%len(colors)]
                xx=x+side*.245
                yy=.78+row*.64
                h=.26+random.random()*.09
                key=f'Goods_{shelf}_{level}_{row}_{side}'
                cube(key,(xx,yy,z+.04+h/2),(.26,.34,h),mat,'Interior',0)
                cube(key+'_Label',(xx,yy-.176,z+.08+h*.55),(.17,.008,.085),M['white'],'Interior',0)
for fridge,x in enumerate([-2,.55,3.1]):
    for level,z in enumerate([1.12,1.78,2.44]):
        for i in range(5):
            xx=x-.82+i*.41
            key=f'Drink_{fridge}_{level}_{i}'
            mat=colors[(fridge+level+i)%len(colors)]
            cylinder(key,(xx,4.77,z+.20),.10,.33,mat,'Interior',12)
            cylinder(key+'_Cap',(xx,4.77,z+.385),.064,.055,M['white'],'Interior',12)
for i in range(5):
    yy=2.80+i*.24
    cube('Bento_'+str(i),(-2.85,yy,1.59),(.52,.18,.07),M['ink'],'Interior',0)
    cube('BentoRice_'+str(i),(-2.95,yy,1.64),(.19,.14,.035),M['white'],'Interior',0)
    cube('BentoFood_'+str(i),(-2.70,yy,1.64),(.16,.14,.035),M['red'],'Interior',0)
for i in range(5):
    book=cube('Magazine_'+str(i),(-3.06+i*.09,-.22,1.58),(.07,.25,.40),colors[i],'Interior',0)
    book.rotation_euler[0]=-.20
for i in range(3):
    sphere('OdenFood_'+str(i),(2.74+i*.19,-.19,2.15),(.075,.075,.065),M['cream'],'Interior')
for i,x in enumerate([-2.8,-1.3]):
    cube('WindowPosterFrame_'+str(i),(x,-1.73,2.38),(.72,.025,.98),M['white'],'Interior',0)
    cube('WindowPosterColor_'+str(i),(x,-1.75,2.45),(.62,.012,.67),[M['teal'],M['pink']][i],'Interior',0)
    text('WindowPosterText_'+str(i),['HOT\nCOFFEE','FRESH\nBENTO'][i],(x,-1.77,2.48),.17,M['white'],'Interior')
    text('WindowPosterPrice_'+str(i),['120 YEN','390 YEN'][i],(x,-1.77,2.03),.10,M['ink'],'Interior')
text('RearLightbox','FRESH EVERY DAY',(.3,5.30,3.86),.24,M['warm'],'Interior')
cube('IndoorMenu',(4.8,3.8,3.5),(.055,1.15,.73),M['cream'],'Interior')
stage(3,['Goods_0_0_0_-1','Drink_0_0_0','Bento_0','Magazine_0','WindowPosterFrame_0','RearLightbox'])
