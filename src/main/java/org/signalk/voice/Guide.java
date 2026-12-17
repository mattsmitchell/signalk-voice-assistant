package org.signalk.voice;
final class Guide {
    static final String[] items = {
        "Hey Bosun","Okay Bosun","Hello Bosun","Okay Sugar Shack","Hey Sugar Shack",
        "What is the state of the batteries","How much solar are we making","What is the battery voltage",
        "What is the port alternator producing","What is the starboard alternator producing",
        "Inverter charger status","How much power are we using","Power summary",
        "What is the wind speed","What is the apparent wind speed","What is the wind direction",
        "What is the water depth","What is our heading","How fast are we going","What is the water temperature",
        "Is the stereo on","Is the VHF on","Is the AIS on","Is SSB Operation on","Is the watermaker on",
        "Is the anchor light on","Are the salon lights on","Is the galley stove light on","Is Starlink on","Which lights are on",
        "What music is playing","What song is on the radio","What song is on the stereo","Who is playing",
        "Skip this song","Pause the music","Resume the music","Turn up the volume","Turn down the stereo",
        "Set the volume to thirty percent","Turn on the salon lights","Turn off the salon lights",
        "Dim the salon lights to fifty percent","Lower the salon lights to twenty percent","Turn on the galley lights",
        "Activate day cruising mode","Activate night cruising mode","Activate anchored mode",
        "What is the wind speed and direction","What is the battery status and solar production"
    };
    static String prompt(int i){return (i<5?"":"Hey Bosun, ")+items[i];}
}
