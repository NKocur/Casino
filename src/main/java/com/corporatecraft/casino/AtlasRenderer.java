package com.corporatecraft.casino;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.map.MapCanvas;
import org.bukkit.map.MapCursor;
import org.bukkit.map.MapCursorCollection;
import org.bukkit.map.MapRenderer;
import org.bukkit.map.MapView;
import org.bukkit.map.MinecraftFont;

final class AtlasRenderer extends MapRenderer {
    private static final Map<SurveyKey,TerrainSurvey> SURVEYS=new ConcurrentHashMap<>();
    private final CityRegistry cities;private final ProtectionZoneRegistry zones;
    private UUID cachedWorld;private int cachedFingerprint,cachedRevision=-1;private long cachedAt;
    private BufferedImage cachedImage;private AtlasProjection cachedProjection;private TerrainSurvey survey;

    AtlasRenderer(CityRegistry cities,ProtectionZoneRegistry zones){super(true);this.cities=cities;this.zones=zones;}

    @Override public void render(MapView view,MapCanvas canvas,org.bukkit.entity.Player player){
        World world=player.getWorld();UUID worldId=world.getUID();
        List<CityDefinition> visibleCities=cities.all().stream().filter(city->city.enabled()&&city.worldId().equals(worldId)).sorted(Comparator.comparing(CityDefinition::id)).toList();
        List<ProtectionZoneDefinition> visibleZones=zones.all().stream().filter(zone->zone.enabled()&&zone.worldId().equals(worldId)).sorted(Comparator.comparing(ProtectionZoneDefinition::id)).toList();
        int fingerprint=31*visibleCities.hashCode()+visibleZones.hashCode();long now=System.currentTimeMillis();
        boolean changed=cachedImage==null||!worldId.equals(cachedWorld)||fingerprint!=cachedFingerprint;
        if(changed){cachedWorld=worldId;cachedFingerprint=fingerprint;cachedProjection=AtlasProjection.covering(visibleCities,visibleZones);SurveyKey key=new SurveyKey(worldId,fingerprint);survey=cachedProjection==null?null:SURVEYS.computeIfAbsent(key,ignored->new TerrainSurvey(world,cachedProjection,visibleZones));cachedRevision=-1;}
        if(survey!=null)survey.pump(world);
        int revision=survey==null?0:survey.revision();
        if(changed||revision!=cachedRevision&&now-cachedAt>=1000L){cachedRevision=revision;cachedAt=now;cachedImage=drawAtlas(world.getName(),visibleCities,visibleZones,cachedProjection,survey);}
        canvas.drawImage(0,0,cachedImage);
        CityDefinition currentCity=cities.at(player.getLocation());ProtectionZoneDefinition currentZone=zones.at(player.getLocation());
        String status=currentCity!=null?currentCity.displayName():currentZone!=null?currentZone.displayName():"Wilderness";
        canvas.drawText(4,119,MinecraftFont.Font,"\u00A744;You: \u00A720;"+shorten(status,16));
        canvas.setCursors(atlasCursors(player.getLocation(),visibleCities,cachedProjection));
    }

    private static BufferedImage drawAtlas(String worldName,List<CityDefinition> cities,List<ProtectionZoneDefinition> zones,AtlasProjection projection,TerrainSurvey survey){
        BufferedImage image=new BufferedImage(128,128,BufferedImage.TYPE_INT_RGB);Graphics2D graphics=image.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_OFF);graphics.setColor(new java.awt.Color(216,188,127));graphics.fillRect(0,0,128,128);
        graphics.setColor(new java.awt.Color(111,70,35));graphics.fillRect(1,1,126,2);graphics.fillRect(1,125,126,2);graphics.fillRect(1,1,2,126);graphics.fillRect(125,1,2,126);
        graphics.setColor(new java.awt.Color(188,151,91));for(int line=22;line<116;line+=12)graphics.drawLine(4,line,123,line);
        graphics.setFont(new Font(Font.SERIF,Font.BOLD,10));graphics.setColor(new java.awt.Color(72,43,24));graphics.drawString("WORLD ATLAS",28,11);
        graphics.setFont(new Font(Font.SANS_SERIF,Font.PLAIN,7));graphics.drawString(shorten(worldName,17),5,16);graphics.setFont(new Font(Font.SERIF,Font.BOLD,9));graphics.drawString("N",116,12);graphics.drawLine(118,14,118,7);graphics.drawLine(118,7,115,10);graphics.drawLine(118,7,121,10);
        if(projection==null){graphics.setFont(new Font(Font.SERIF,Font.BOLD,9));graphics.drawString("No charted regions",22,66);graphics.dispose();return image;}
        if(survey!=null)for(Map.Entry<Integer,java.awt.Color> entry:survey.colors().entrySet()){int key=entry.getKey(),x=key&255,y=(key>>>8)&255;graphics.setColor(entry.getValue());graphics.fillRect(x,y,2,2);}
        graphics.setStroke(new BasicStroke(1.0f));
        for(ProtectionZoneDefinition zone:zones){int left=projection.pixelX(zone.minBlockX()),right=projection.pixelX(zone.maxBlockX()+1.0),top=projection.pixelY(zone.minBlockZ()),bottom=projection.pixelY(zone.maxBlockZ()+1.0);graphics.setColor(new java.awt.Color(42,103,145));graphics.drawRect(left,top,Math.max(3,right-left),Math.max(3,bottom-top));}
        for(CityDefinition city:cities){int left=projection.pixelX(city.minBlockX()),right=projection.pixelX(city.maxBlockX()+1.0),top=projection.pixelY(city.minBlockZ()),bottom=projection.pixelY(city.maxBlockZ()+1.0),width=Math.max(3,right-left),height=Math.max(3,bottom-top);float hue=Math.floorMod(city.id().hashCode(),360)/360.0f;graphics.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER,.30f));graphics.setColor(java.awt.Color.getHSBColor(hue,.42f,.82f));graphics.fillRect(left,top,width,height);graphics.setComposite(AlphaComposite.SrcOver);graphics.setColor(new java.awt.Color(65,42,26));graphics.drawRect(left,top,width,height);drawChunkGrid(graphics,city,projection,left,right,top,bottom);}
        graphics.dispose();return image;
    }

    private static java.awt.Color surfaceColor(Material material){String name=material.name();if(name.contains("WATER")||name.contains("ICE"))return new java.awt.Color(71,112,151);if(name.contains("LAVA")||name.contains("MAGMA"))return new java.awt.Color(188,76,38);if(name.contains("SAND")||name.contains("END_STONE"))return new java.awt.Color(205,188,126);if(name.contains("SNOW")||name.contains("QUARTZ"))return new java.awt.Color(226,225,211);if(name.contains("LEAVES")||name.contains("MOSS"))return new java.awt.Color(57,104,55);if(name.contains("GRASS")||name.contains("FERN")||name.contains("VINE"))return new java.awt.Color(92,132,67);if(name.contains("WOOD")||name.contains("LOG")||name.contains("PLANK"))return new java.awt.Color(130,98,60);if(name.contains("STONE")||name.contains("DEEPSLATE")||name.contains("ORE"))return new java.awt.Color(119,116,108);if(name.contains("NETHERRACK")||name.contains("CRIMSON"))return new java.awt.Color(116,55,52);if(name.contains("DIRT")||name.contains("MUD")||name.contains("PODZOL"))return new java.awt.Color(119,91,57);return new java.awt.Color(160,145,102);}
    private static void drawChunkGrid(Graphics2D graphics,CityDefinition city,AtlasProjection projection,int left,int right,int top,int bottom){if(right-left<8||bottom-top<8)return;graphics.setColor(new java.awt.Color(77,57,38,90));for(int chunk=city.minChunkX()+1;chunk<=city.maxChunkX();chunk++){int x=projection.pixelX(chunk*16.0);if(x>left&&x<right)graphics.drawLine(x,top,x,bottom);}for(int chunk=city.minChunkZ()+1;chunk<=city.maxChunkZ();chunk++){int y=projection.pixelY(chunk*16.0);if(y>top&&y<bottom)graphics.drawLine(left,y,right,y);}}
    private static MapCursorCollection atlasCursors(Location location,List<CityDefinition> cities,AtlasProjection projection){MapCursorCollection cursors=new MapCursorCollection();if(projection==null)return cursors;for(CityDefinition city:cities){int cityX=projection.pixelX(city.centerChunkX()*16.0+8),cityY=projection.pixelY(city.centerChunkZ()*16.0+8);if(cityX<AtlasProjection.LEFT||cityX>AtlasProjection.RIGHT||cityY<AtlasProjection.TOP||cityY>AtlasProjection.BOTTOM)continue;cursors.addCursor(new MapCursor(AtlasProjection.cursorCoordinate(cityX),AtlasProjection.cursorCoordinate(cityY),(byte)0,MapCursor.Type.RED_MARKER,true,city.displayName()));}boolean inside=projection.contains(location.getX(),location.getZ());int x=projection.clampedPixelX(location.getX()),y=projection.clampedPixelY(location.getZ()),direction=Math.floorMod((int)Math.floor(location.getYaw()*16.0/360.0),16);cursors.addCursor(new MapCursor(AtlasProjection.cursorCoordinate(x),AtlasProjection.cursorCoordinate(y),(byte)direction,inside?MapCursor.Type.PLAYER:MapCursor.Type.PLAYER_OFF_MAP,true,"You are here"));return cursors;}
    private static String shorten(String value,int maximum){if(value==null)return"";return value.length()<=maximum?value:value.substring(0,Math.max(1,maximum-3))+"...";}

    private record SurveyKey(UUID worldId,int fingerprint){}
    private record Sample(int pixelX,int pixelY,int blockX,int blockZ){}
    private record ChunkSamples(int chunkX,int chunkZ,List<Sample> samples){}
    private static final class TerrainSurvey{
        private final ArrayDeque<ChunkSamples> pending=new ArrayDeque<>();private final ConcurrentHashMap<Integer,java.awt.Color> colors=new ConcurrentHashMap<>();private final AtomicInteger inFlight=new AtomicInteger(),revision=new AtomicInteger();
        TerrainSurvey(World world,AtlasProjection projection,List<ProtectionZoneDefinition> zones){Map<Long,List<Sample>> grouped=new LinkedHashMap<>();final int step=2;for(int pixelY=AtlasProjection.TOP;pixelY<=AtlasProjection.BOTTOM;pixelY+=step)for(int pixelX=AtlasProjection.LEFT;pixelX<=AtlasProjection.RIGHT;pixelX+=step){int blockX=(int)Math.floor(projection.worldX(pixelX)),blockZ=(int)Math.floor(projection.worldZ(pixelY)),chunkX=blockX>>4,chunkZ=blockZ>>4;if(!zones.isEmpty()&&zones.stream().noneMatch(zone->zone.contains(world.getUID(),chunkX,chunkZ)))continue;if(!world.isChunkGenerated(chunkX,chunkZ))continue;long key=((long)chunkX<<32)^(chunkZ&0xffffffffL);grouped.computeIfAbsent(key,ignored->new ArrayList<>()).add(new Sample(pixelX,pixelY,blockX,blockZ));}for(List<Sample> samples:grouped.values()){Sample first=samples.getFirst();pending.add(new ChunkSamples(first.blockX()>>4,first.blockZ()>>4,List.copyOf(samples)));}}
        void pump(World world){while(inFlight.get()<2){ChunkSamples group=pending.poll();if(group==null)return;boolean wasLoaded=world.isChunkLoaded(group.chunkX(),group.chunkZ());inFlight.incrementAndGet();world.getChunkAtAsync(group.chunkX(),group.chunkZ(),false,chunk->{try{for(Sample sample:group.samples()){Material material=world.getHighestBlockAt(sample.blockX(),sample.blockZ(),HeightMap.WORLD_SURFACE).getType();colors.put(sample.pixelX()|(sample.pixelY()<<8),surfaceColor(material));}revision.incrementAndGet();}finally{inFlight.decrementAndGet();if(!wasLoaded)world.unloadChunkRequest(group.chunkX(),group.chunkZ());}});}}
        Map<Integer,java.awt.Color> colors(){return colors;}int revision(){return revision.get();}
    }
}
