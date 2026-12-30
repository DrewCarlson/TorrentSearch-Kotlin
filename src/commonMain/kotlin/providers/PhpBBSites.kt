package torrentsearch.providers

import torrentsearch.ProviderAccess
import torrentsearch.models.Category.ANIME
import torrentsearch.models.Category.APPS
import torrentsearch.models.Category.AUDIO
import torrentsearch.models.Category.AUDIOBOOKS
import torrentsearch.models.Category.BOOKS
import torrentsearch.models.Category.COMICS
import torrentsearch.models.Category.DOCUMENTARIES
import torrentsearch.models.Category.GAMES
import torrentsearch.models.Category.MOVIES
import torrentsearch.models.Category.MUSIC
import torrentsearch.models.Category.OTHER
import torrentsearch.models.Category.TV
import torrentsearch.models.Category.XXX

internal val phpBBSites = listOf(
    classic(
        "pier720", "720pier",
        addresses = listOf("https://720pier.ru"),
        language = "ru-RU",
        categories = mapOf(
            TV to (
                "30,32,34,36,37,38,41,42,43,44,45,46,48,49,50,51,52,53," +
                    "54,55,56,58,64,65,66,68,70,71,72,73,74,75,76,77,78,79," +
                    "80,81,82,85,87,88,92,93,94,95,97,98,99,100,101,102,103,105," +
                    "106,107,108,110,111,112,113,114,117,118,119,120,121,122,123,124,125"
                ),
        ),
        route = SearchRoute(
            path = "/search.php",
            query = "keywords",
            filter = CategoryFilter.NONE,
            paging = Paging.START,
            fields = mapOf(
                "terms" to "all", "sc" to "1", "sf" to "firstpost",
                "sr" to "topics", "sk" to "t", "sd" to "d",
                "st" to "0", "ch" to "300", "t" to "0",
                "submit" to "Search",
            ),
        ),
        layout = Listing(
            row = "li.row",
            details = "a.topictitle",
            stats = ListingStats(
                "div.list-inner div[style='float:right;']",
                "dd.posts span.my_tt.seed",
                "dd.posts span.my_tt.leech",
                "dd.views span.my_tt.complet",
                "div.left-box time",
            ),
            file = FileLink.DETAILS,
        ),
        minutes = 3600,
        ratio = 0.8,
    ),
    classic(
        "animebybelka",
        "Anime by Belka",
        addresses = listOf("https://anibelka.com"),
        language = "ru-RU",
        access = ProviderAccess.SEMI_PRIVATE,
        categories = mapOf(
            ANIME to "32,33,34,37,39,52,81",
            MOVIES to "36",
            AUDIO to "7",
            COMICS to "8",
            OTHER to "9,21,84,85,86,87,88",
        ),
        route = SearchRoute(
            path = "/search.php",
            query = "keywords",
            filter = CategoryFilter.PHPBB,
            paging = Paging.START,
            fields = mapOf(
                "tracker_search" to "tracker", "terms" to "all", "sc" to "1",
                "sf" to "titleonly", "sr" to "topics", "sk" to "t",
                "sd" to "d", "st" to "0", "ch" to "300",
                "t" to "0",
            ),
        ),
        layout = Listing(
            row = "tr",
            details = "a.topictitle",
            stats = ListingStats("p b", "span.seed", "span.leech", "span.complet"),
        ),
    ),
    classic(
        "korsar",
        "Korsar",
        addresses = listOf("https://filbi1976.org", legacyHttp("filbi1976.org")),
        language = "ru-RU",
        legacyHosts = setOf("korsar.info", "korsar.rest", "korsar.tv"),
        categories = mapOf(
            MOVIES to (
                "1,49,153,186,203,205,268,654,655,656,657,658,659,660,661,662,663,664," +
                    "665,666,676,837,838,848,913,922,923,943,944"
                ),
            TV to (
                "33,34,35,108,109,130,266,267,319,320,321,322,323,324,325,326,327,328," +
                    "329,330,331,332,333,334,335,338,339,340,680,681,682,683,684,685,686,800," +
                    "801,906,910,916,917"
                ),
            DOCUMENTARIES to (
                "46,47,77,79,84,85,86,88,91,92,98,99,100,148,187,283,284,285," +
                    "286,288,289,290,291,573,689,690,692,693,694,695,696,697,698,699,700,701," +
                    "893"
                ),
            ANIME to (
                "73,74,75,76,292,294,295,297,299,301,302,303,304,688,807,841,867,872," +
                    "874,875,876,877,878,879,880"
                ),
            AUDIO to "32,341,344,362,376,387,483,490,505,524,531,536,551,622,653,771,779,788",
            MUSIC to (
                "36,134,345,348,366,368,378,379,380,383,484,498,506,507,522,523,527,528," +
                    "529,530,532,533,534,535,537,538,539,541,542,543,544,545,546,547,548,549," +
                    "550,552,553,554,555,556,557,558,559,560,561,562,564,565,569,570,571,572," +
                    "588,589,620,621,623,624,629,630,631,632,633,634,635,636,642,643,644,645," +
                    "772,773,780,781,785,786,787,843,844,845,846,889"
                ),
            AUDIOBOOKS to (
                "45,48,126,141,388,389,390,391,392,394,395,396,397,398,399,400,401,402," +
                    "404,405,406,407,408"
                ),
            BOOKS to (
                "37,39,102,103,104,105,106,107,128,311,312,313,314,315,316,317,318,409," +
                    "410,411,412,413,414,415,416,417,418,419,420,421,422,423,424,425,426,427," +
                    "428,429,430,431,432,433,434,435,436,437,438,439,440,441,443,444,445,446," +
                    "447,448,451,454,455,456,457,458,459,460,461,462,463,464,465,466,467,468," +
                    "470,471,472,473,474,475,479,677,678,679"
                ),
            OTHER to "774,775,776,777,778",
            APPS to (
                "38,40,41,42,43,112,113,114,115,116,117,273,274,275,276,278,282,517," +
                    "518,667,668,669,670,671,672,673,674,675"
                ),
            GAMES to "30,44,80,81",
        ),
        route = SearchRoute(
            path = "/search.php",
            query = "keywords",
            filter = CategoryFilter.PHPBB,
            paging = Paging.START,
            fields = mapOf(
                "fid[]" to "0", "t" to "0", "cs" to "1",
                "cs_post" to "1", "sc" to "1", "cs_where" to "title",
                "submit" to "Hand+Search", "cs_format" to "0", "cs_year" to "0",
                "cs_filter" to "0", "sk" to "t", "sd" to "d",
                "cs_private" to "0",
            ),
        ),
        layout = Listing(
            row = "li.row",
            details = "a.topictitle",
            stats = ListingStats("dt", "span.seed", "span.leech", "span.complet"),
        ),
    ),
    classic(
        "opensharing",
        "OpenSharing",
        addresses = listOf("https://opensharing.org"),
        language = "ru-RU",
        access = ProviderAccess.PUBLIC,
        categories = mapOf(
            XXX to (
                "2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18,19," +
                    "20,21,23,24,26,27,28,29,30,32,33,34,35,36,37,38,39,40," +
                    "41,42,43,44,45,46,47,48,49,50,51,52,53,54,55,56,57,58," +
                    "59,60,61,62,63,64,65,66,67,68,69,70,71,72,73,74,75,76," +
                    "77,78,79,80,81,82,83,84,85,86,87,88,89,90,91,92,93,94," +
                    "95,96,97,98,99,100,101,102,103,104,105,106,107,108,109,110,112,113," +
                    "114,115,116,117"
                ),
        ),
        route = SearchRoute(
            path = "/search.php",
            query = "keywords",
            filter = CategoryFilter.PHPBB,
            paging = Paging.START,
            fields = mapOf(
                "tracker_search" to "torrent", "terms" to "all", "sc" to "1",
                "sf" to "titleonly", "sr" to "topics", "sk" to "t",
                "sd" to "d", "st" to "0", "ch" to "300",
                "t" to "0", "submit" to "Поиск",
            ),
        ),
        layout = Listing(
            row = "tr",
            details = "a.topictitle",
            stats = ListingStats("p.gensmall > b", "span.seed", "span.leech", "span.complet", "a.topictitle"),
        ),
    ),
    classic(
        "riperam", "RiperAM",
        addresses = listOf("https://riperam.org"),
        language = "ru-RU",
        legacyHosts = setOf("riper.online"),
        access = ProviderAccess.SEMI_PRIVATE,
        categories = mapOf(
            MOVIES to (
                "12,13,50,51,52,238,239,251,349,350,351,352,371,420,424,425,1404,1475," +
                    "1476,1497"
                ),
            ANIME to "14,15,16,17,18,232,245,246,423,591,592,594,595,596,597",
            TV to (
                "19,20,21,22,23,25,33,48,59,65,89,118,127,131,145,146,151,152," +
                    "153,160,162,178,183,185,188,189,190,191,192,198,199,201,209,210,211,216," +
                    "225,226,229,240,241,242,252,255,266,267,268,269,270,279,280,281,319,325," +
                    "326,328,329,331,332,333,334,335,336,344,346,348,353,354,359,360,363,364," +
                    "365,366,372,445,446,447,448,451,452,456,457,459,460,463,468,469,470,471," +
                    "472,475,477,478,479,480,489,490,491,492,493,494,495,496,497,501,505,509," +
                    "511,514,515,516,520,521,522,526,527,529,530,531,532,533,535,536,537,538," +
                    "540,541,543,544,545,547,550,551,559,561,565,574,575,576,577,579,584,585," +
                    "586,587,588,589,601,605,606,614,616,622,628,630,632,633,634,636,637,639," +
                    "640,641,643,644,647,649,653,654,656,658,659,660,661,668,670,671,674,675," +
                    "677,679,680,681,682,683,684,687,689,690,691,692,693,694,696,697,698,699," +
                    "702,706,707,708,710,711,713,714,715,718,719,727,730,731,732,733,735,736," +
                    "737,738,740,741,742,743,744,746,748,750,752,754,755,756,761,762,763,764," +
                    "765,766,767,768,769,771,772,773,774,775,778,779,780,785,786,787,788,789," +
                    "790,791,792,793,794,795,797,798,799,800,801,803,804,805,957,958,960,961," +
                    "962,963,964,966,967,969,970,971,972,973,974,975,976,977,978,979,980,981," +
                    "983,984,985,986,988,989,990,991,992,994,995,996,997,998,1002,1003,1004,1005," +
                    "1006,1009,1010,1011,1013,1015,1016,1017,1018,1019,1021,1022,1023,1024,1025,1026,1028,1030," +
                    "1031,1032,1033,1034,1035,1038,1039,1040,1042,1043,1044,1045,1046,1047,1048,1049,1052,1053," +
                    "1054,1055,1056,1057,1058,1059,1060,1061,1062,1063,1064,1070,1071,1072,1073,1074,1075,1076," +
                    "1077,1078,1080,1081,1082,1083,1084,1086,1087,1088,1089,1091,1092,1093,1094,1095,1096,1097," +
                    "1098,1099,1100,1101,1102,1103,1104,1106,1107,1108,1110,1112,1113,1115,1117,1118,1121,1123," +
                    "1124,1125,1126,1127,1128,1129,1131,1132,1133,1134,1135,1136,1137,1138,1140,1141,1142,1143," +
                    "1146,1147,1150,1151,1154,1155,1156,1157,1158,1159,1160,1161,1162,1163,1164,1165,1166,1170," +
                    "1178,1179,1180,1181,1183,1184,1185,1186,1189,1190,1191,1192,1193,1194,1196,1223,1224,1227," +
                    "1228,1231,1232,1233,1235,1276,1278,1280,1281,1284,1285,1286,1287,1290,1291,1299,1301,1302," +
                    "1309,1401,1468,1469,1483,1484"
                ),
            DOCUMENTARIES to (
                "24,63,68,69,88,194,323,324,327,330,337,498,648,650,652,655,669,672," +
                    "673,701,704,705,728,729,739,758,759,796,802,965,999,1007,1029,1041,1067,1085," +
                    "1111,1119,1120,1122,1145,1148,1149,1152,1153,1195,1198,1230,1279,1288,1307,1400,1402,1405," +
                    "1460,1461,1470,1477,1478,1479,1481,1488,1493"
                ),
            GAMES to (
                "298,300,302,303,305,307,309,311,312,313,338,665,717,807,808,809,810,811," +
                    "812,864,938,1202,1203,1204,1205,1206,1207,1208,1209,1210,1211,1212,1213,1214,1215,1225," +
                    "1415,1489"
                ),
            APPS to (
                "382,391,399,400,401,402,403,404,405,406,407,408,724,1237,1238,1239,1240,1241," +
                    "1242,1243,1244,1245,1247,1248,1249,1251,1254,1255,1256,1257,1258,1259,1260,1261,1262,1263," +
                    "1270,1271,1275,1393,1408,1409,1411,1418,1419,1420,1421,1422,1423,1424,1480,1486"
                ),
            OTHER to "726,1272,1273,1292,1298,1300,1310,1353,1390,1391,1392,1406,1707",
            AUDIO to (
                "26,70,71,72,73,74,75,76,77,78,79,80,81,82,83,84,85,86," +
                    "87,96,97,98,99,100,101,102,103,243,1372"
                ),
            MUSIC to (
                "1354,1355,1356,1357,1358,1359,1360,1361,1362,1363,1364,1365,1366,1367,1368,1369,1370,1371," +
                    "1373,1374,1375,1376,1377,1378,1379,1380,1381,1382,1383,1384,1385,1386,1387,1388,1389"
                ),
            BOOKS to (
                "663,1036,1037,1312,1313,1315,1316,1317,1318,1319,1320,1321,1322,1323,1324,1325,1326,1328," +
                    "1329,1330,1331,1332,1333,1334,1335,1336,1337,1338,1339,1340,1341,1342,1343,1344,1345,1346," +
                    "1347,1348,1349,1350,1351,1396,1397,1398,1399,1462,1471,1474,1485,1494"
                ),
        ),
        route = SearchRoute(
            path = "/search.php",
            query = "keywords",
            filter = CategoryFilter.PHPBB,
            paging = Paging.START,
            fields = mapOf(
                "tracker_search" to "torrent", "terms" to "all", "fp" to "0",
                "sc" to "1", "sf" to "titleonly", "sr" to "topics",
                "sk" to "t", "sd" to "d", "st" to "0",
                "ch" to "300", "t" to "0",
            ),
        ),
        layout = Listing(
            row = "li.row",
            details = "a.topictitle",
            stats = ListingStats("dt", "dd.posts span.seed", "dd.posts span.leech", "dd.views span.complet", "dt"),
        ),
        login = LoginForm(
            page = "/ucp.php?mode=login",
            submit = "/ucp.php?mode=login",
            fields = mapOf("autologin" to "true"),
            selector = "form#login",
            useAction = true,
        ),
    ),
    classic(
        "torrent-pirat",
        "torrent-pirat",
        addresses = listOf(legacyHttp("www.torrent-pirat.com")),
        language = "ru-RU",
        access = ProviderAccess.PUBLIC,
        categories = mapOf(
            XXX to (
                "1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18," +
                    "19,20,21,23,24,26,27,28,29,30,32,33,34,35,36,37,38,39," +
                    "40,41,42,43,44,45,46,47,48,49,50,51,52,53,54,55,56,57," +
                    "58,59,60,61,62,63,64,65,66,67,68,69,70,71,72,73,74,75," +
                    "76,77,78,79,80,81,82,83,84,85,86,87,88,89,90,91,92,93," +
                    "94,95,96,97,98,99,100,101,102,103,104,105,106,107,108,109,110,112," +
                    "113,114,115,116"
                ),
        ),
        route = SearchRoute(
            path = "/search.php",
            query = "keywords",
            filter = CategoryFilter.PHPBB,
            paging = Paging.START,
            fields = mapOf(
                "tracker_search" to "torrent", "terms" to "all", "fp" to "1",
                "sc" to "1", "sf" to "titleonly", "sr" to "topics",
                "sk" to "t", "sd" to "d", "st" to "0",
                "ch" to "300", "t" to "0", "submit" to "Search",
            ),
            delay = 5,
        ),
        layout = Listing(
            row = "tr",
            details = "a.topictitle",
            stats = ListingStats("p.gensmall", "span.seed", "span.leech", "span.complet"),
        ),
    ),
)
