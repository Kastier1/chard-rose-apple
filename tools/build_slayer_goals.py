"""Builds slayer_goals.json: each slayer master's task weights and costs, and the training goals' task ratings.

Usage: python3 tools/build_slayer_goals.py src/main/resources/com/combatgearorganizer/slayer/slayer_locations.json \
           src/main/resources/com/combatgearorganizer/slayer/slayer_goals.json

Reads tools/data/wiki_master_tasks.json (rows copied from the OSRS Wiki task tables) and maps the wiki's task names
onto the bundled task names and ids. No network calls. The goal ratings below cite the wiki pages they come from.
Master facts (points per task, block and skip costs, block slots, entry requirements): the wiki's "Slayer master",
"Slayer reward point", "Slayer Rewards" and "Mortimer" pages.
"""
import json,re,sys
loc=json.load(open(sys.argv[1]))
names={t['name']:t['taskId'] for t in loc['tasks']}
import os
HERE=os.path.dirname(os.path.abspath(__file__))
raw=json.load(open(os.path.join(HERE,'data','wiki_master_tasks.json')))['masters']
special={'dog slayer task':'Dogs','dog_(disambiguation)':'Dogs','monkey_(monster)':'Monkeys','flesh crawler':'Fleshcrawlers',
 'zygomites':'Mutated zygomites','boss#boss_slayer':'Bosses','wilderness boss':'Bosses','venators':'Venators','harpie bug swarm':'Harpie bug swarms',
 'cave kraken':'Cave kraken','cave krakens':'Cave kraken','kalphite':'Kalphite','kalphites':'Kalphite','dwarves':'Dwarves','elves':'Elves','werewolf':'Werewolves',
 'wolf':'Wolves','suqah':'Suqahs','jelly':'Jellies','hydra':'Hydras','scabarites':'Scabarites','lesser nagua':'Lesser Nagua','turoth':'Turoth','kurask':'Kurask','tzhaar':'TzHaar','nechryael':'Nechryael','bloodveld':'Bloodveld','bloodvelds':'Bloodveld','dagannoth':'Dagannoth','ankou':'Ankou','crabs':'Crabs','lizardmen':'Lizardmen','catablepon':'Catablepon','cockatrice':'Cockatrice','aviansie':'Aviansies','dark beast':'Dark beasts','cave bug':'Cave bugs','rockslug':'Rockslugs','icefiend':'Icefiends','shades':'Shades','ghouls':'Ghouls','mammoth':'Mammoths','black knight':'Black knights','hill giant':'Hill giants'}
low={n.lower():n for n in names}
def find(w):
    k=w.lower()
    if k in special: return special[k]
    for c in (k, k+'s', k+'es', re.sub('y$','ies',k), re.sub('f$','ves',k)):
        if c in low: return low[c]
    raise SystemExit('no match '+w)
def req(t):
    d={}
    for sk in ('Slayer','Combat','Sailing','Defence','Magic','Firemaking'):
        m=re.search(sk+r' (\d+)',t)
        if m: d[sk.lower()]=int(m.group(1))
    m=re.search(r'nlocked the (.+?) ability',t)
    if m: d['unlock']=m.group(1)
    q=re.sub(r'(Slayer|Combat|Sailing|Defence|Magic|Firemaking) \d+,?\s*','',t)
    q=re.sub(r',?\s*[Uu]nlocked the .+? ability','',q).strip(' ,')
    if q: d['note']=q[0].upper()+q[1:]
    return d
meta={'Turael':(1,0,40,30,6),'Spria':(9,0,40,30,6),'Mazchna':(2,6,50,30,6),'Vannaka':(3,8,60,30,6),'Chaeldar':(4,10,70,30,6),'Konar':(8,18,80,30,6),'Nieve':(6,12,90,30,6),'Duradel':(5,15,100,30,6),'Krystilia':(7,25,100,30,6),'Mortimer':(10,0,120,100,2)}
masterReq={'Turael':{},'Spria':{},'Mazchna':{'combat':20},'Vannaka':{'combat':40},'Chaeldar':{'combat':70},'Konar':{'combat':75},'Nieve':{'combat':85},'Duradel':{'combat':100,'slayer':50},'Krystilia':{},'Mortimer':{'combat':100,'slayer':70}}
out=[]
for m,rows in raw.items():
    mid,pts,blk,skip,slots=meta[m]
    tasks=[]
    for n,w,r in rows:
        nm=find(n); e={'task':nm,'taskId':names.get(nm,0),'weight':w}; e.update(req(r)); tasks.append(e)
    tasks.sort(key=lambda e:e['task'])
    o={'master':m,'id':mid,'points':pts,'blockCost':blk,'skipCost':skip,'blockSlots':slots,'requires':masterReq[m],'tasks':tasks}
    if m=='Mortimer': o['choices']=2
    out.append(o)
out.sort(key=lambda o:o['id'])
masters=out
missing=[t['task'] for o in out for t in o['tasks'] if t['taskId']==0]
assert set(missing)<={'Bosses','Venators'}, missing
print({o['master']:(len(o['tasks']),sum(t['weight'] for t in o['tasks'])) for o in out})


# --- training goals ---
best='best';good='good';ok='ok'
# Konar rolls one of a task's places with equal chance (wiki Konar quo Maten, Mod Ash). Barrage only suits the
# multicombat places named here; the count is all her places for the task, from her task table.
konar={'Smoke devils':(['Smoke Devil Dungeon'],1),'Dust devils':(['Catacombs of Kourend','Smoke Dungeon'],2),
 'Nechryael':(['Catacombs of Kourend'],3),'Abyssal demons':(['Catacombs of Kourend'],3),'Ankou':(['Catacombs of Kourend'],3),
 'Jellies':(['Catacombs of Kourend'],3),'Fire giants':(['Catacombs of Kourend'],7)}
ice=[
 ('Smoke devils',best,'150k','Smoke Devil Dungeon. The fastest Slayer XP on the wiki\'s task list.',None),
 ('Dust devils',best,'100-110k','Catacombs of Kourend or the Smoke Dungeon.',None),
 ('Nechryael',best,'100k','Greater nechryael in the Catacombs of Kourend.',None),
 ('Abyssal demons',good,'80k','Catacombs of Kourend. They teleport you around, so the wiki favours Smoke Barrage over Ice.',None),
 ('Ankou',good,'55k','Catacombs of Kourend, or the Wilderness Slayer Cave. Drops don\'t cover the runes.',None),
 ('Jellies',good,None,'Warped jellies in the Catacombs of Kourend.',None),
 ('Fire giants',ok,'40k','Catacombs of Kourend. The wiki: do it for Magic XP, otherwise skip.',['Vannaka','Chaeldar','Konar','Nieve','Duradel']),
 ('Araxytes',ok,None,'Can be stacked by running through them diagonally, but the wiki prefers the Venator bow.',None),
 ('TzHaar',ok,'100k','Inner Mor Ul Rek with Blood Barrage, not Ice. Needs a fire cape and the Hot stuff unlock.',None),
 ('Bandits',ok,None,'Bandit Camp: barrage the level 130 bandits.',['Krystilia']),
]
goal={'key':'iceBarrage','name':'Magic: Ice Barrage','tasks':[],'masterNotes':{
 'Konar':'Konar picks the place, each of a task\'s places equally likely. Her barrage tasks only count when she sends you to a multicombat place such as the Catacombs of Kourend; the chances here allow for that.',
 'Krystilia':'All her tasks are in the Wilderness. Her abyssal demon, dust devil, jelly and nechryael tasks can be turned on and off for free. In the Wilderness Slayer Cave the wiki prefers Blood Barrage.',
 'Mortimer':'Offers 2 tasks to choose from (3 after 50 of his tasks). Skips cost 100 points and Turael can\'t swap his tasks.'},
 'sources':['https://oldschool.runescape.wiki/w/Slayer_training#Task_summary','https://oldschool.runescape.wiki/w/Mortimer/Strategies','https://oldschool.runescape.wiki/w/Krystilia/Strategies','Slayer task/<task> pages']}
for t,r,xp,n,ms in ice:
    e={'task':t,'rating':r,'note':n}
    if xp: e['xpHour']=xp
    if ms: e['masters']=ms
    if t in konar: e['konarPlaces']={'good':konar[t][0],'total':konar[t][1]}
    goal['tasks'].append(e)
about=('Slayer master task lists, weights, requirements, block and skip costs from the OSRS Wiki master pages and '
 '"<master>/Slayer assignments" pages, and Slayer reward point; goal ratings from the pages in each goal\'s sources. '
 'Read 2026-12-12. CC BY-NC-SA 3.0, see NOTICE.md.')
json.dump({'about':about,'pointsStreakFactor':1.775,'masters':masters,'goals':[goal]},open(sys.argv[2],'w'),indent='\t')
