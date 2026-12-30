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

internal val forumSearchFields = mapOf(
    "f[]" to "-1", "prev_allw" to "1", "prev_a" to "0",
    "prev_dla" to "0", "prev_dlc" to "0", "prev_dld" to "0",
    "prev_dlw" to "0", "prev_my" to "0", "prev_new" to "0",
    "prev_sd" to "0", "prev_da" to "1", "prev_dc" to "0",
    "prev_df" to "1", "prev_ds" to "0", "prev_tor_type" to "0",
    "o" to "1", "s" to "2", "dc" to "0",
    "df" to "1", "da" to "1", "ds" to "0",
    "tm" to "-1", "sns" to "-1", "srg" to "-1",
    "allw" to "1",
)

internal val torrentPierSites = listOf(
    classic(
        "booktracker", "BookTracker",
        addresses = listOf("https://booktracker.org"),
        language = "ru-RU",
        access = ProviderAccess.SEMI_PRIVATE,
        categories = mapOf(
            BOOKS to "1",
        ),
        route = SearchRoute(
            path = "/tracker.php",
            query = "nm",
            filter = CategoryFilter.NONE,
            paging = Paging.START,
            fields = mapOf("o" to "1", "s" to "desc", "tm" to "-1", "sns" to "-1"),
        ),
        layout = Listing(
            row = "tr[id^='tor_']",
            details = "a.tLink",
            stats = ListingStats(
                "td:nth-child(6) > u",
                "td.seedmed > b",
                "td.leechmed > b",
                "td:nth-child(9)",
                "td:last-child > u",
            ),
        ),
        login = LoginForm(
            page = "/login.php",
            submit = "/login.php",
            user = "login_username",
            password = "login_password",
            fields = mapOf("redirect" to "index.php", "autologin" to "1"),
            selector = "form[action$='/login.php']",
            useAction = true,
        ),
    ),
    classic(
        "file-tracker", "File-Tracker",
        addresses = listOf("https://file-tracker.net"),
        language = "ru-RU",
        access = ProviderAccess.SEMI_PRIVATE,
        categories = mapOf(
            MOVIES to (
                "62,69,70,71,73,74,136,229,250,333,334,335,336,337,339,379,380,381," +
                    "382,385,386,387,388,442,443,613,638,733,734,741,742,743,744,747,748,906," +
                    "907,921,922,962,981,984,985,987,988,990,991,994,996,997,999,1000,1002,1003"
                ),
            TV to (
                "10,64,65,66,79,80,81,82,89,92,95,198,199,200,214,215,216,217," +
                    "218,219,220,248,249,251,252,268,271,272,277,279,330,332,341,349,350,351," +
                    "354,355,356,357,358,359,360,361,362,363,364,365,377,383,384,390,463,468," +
                    "474,545,573,575,594,598,599,600,609,610,612,614,617,618,619,620,632,635," +
                    "639,653,654,655,656,657,658,659,660,661,673,677,678,681,701,702,731,735," +
                    "870,879,898,910,968,969,970"
                ),
            ANIME to "303,304,306,307,308,315,316,317,601,602,715",
            MUSIC to (
                "124,125,126,127,128,131,132,133,134,147,148,149,151,152,153,155,156,157," +
                    "158,180,221,223,224,259,288,326,448,454,455,572,825,826,827,828,829,830," +
                    "833,834,839,841,842,843,844,846,847,848,849,850,851,852,871,924,929,930," +
                    "931,932,933,934,935,936,938,939,940,941,942,943,944,945,946,947,948,949," +
                    "950,951,952,953,954,955,956"
                ),
            GAMES to (
                "16,17,18,19,20,99,101,102,103,104,105,107,108,109,111,112,113,116," +
                    "258,450,471,662,679,695,717,718,719,720,721,722,724,885,920,923,989"
                ),
            APPS to (
                "165,166,167,168,169,170,171,174,175,264,265,280,281,282,283,284,285,286," +
                    "328,344,345,348,426,428,429,430,434,437,465,508,509,510,511,513,514,515," +
                    "516,518,520,521,522,524,525,526,527,528,529,530,533,534,535,536,537,539," +
                    "540,541,542,543,551,553,554,555,557,558,559,560,561,583,607,674,675,680," +
                    "708,710,732,739,822,823,824,875,883,887,909,913,960,961,965,967,972,973," +
                    "998"
                ),
            OTHER to "57,367,368,369,370,376,433,435,436,912",
            AUDIO to (
                "129,130,222,289,290,291,687,749,751,831,832,840,845,853,858,859,860,861," +
                    "862,863,864,865,866,867,928"
                ),
            BOOKS to (
                "61,181,182,183,184,185,466,467,584,585,586,664,665,666,672,703,782,793," +
                    "888,889,890,891,892,893,894,895,896,897,966"
                ),
            AUDIOBOOKS to "21,190,191,192,441,464,684,685,686,693,736,816",
            XXX to "176,177,178,179,571,577,812,813,814,815,817,820,882,963,964",
        ),
        route = SearchRoute(
            path = "/tracker.php",
            query = "nm",
            filter = CategoryFilter.FORUM,
            paging = Paging.START,
            post = true,
            charset = LegacyCharset.CYRILLIC,
            fields = mapOf(
                "f[]" to "-1", "prev_allw" to "1", "prev_a" to "0",
                "prev_dla" to "0", "prev_dlc" to "0", "prev_dld" to "0",
                "prev_dlw" to "0", "prev_my" to "0", "prev_new" to "0",
                "prev_sd" to "0", "prev_da" to "1", "prev_dc" to "0",
                "prev_df" to "1", "prev_ds" to "0", "o" to "1",
                "s" to "2", "dc" to "0", "df" to "1",
                "da" to "1", "ds" to "0", "tm" to "-1",
                "sns" to "-1", "allw" to "1", "submit" to "%A0%A0Search%A0%A0",
            ),
        ),
        layout = Listing(
            row = "tr[id^='tor_']",
            details = "a.genmed, a.seedmed",
            stats = ListingStats(
                "td:nth-child(6) > u",
                "td.seedmed > b",
                "td.leechmed > b",
                "td:nth-child(9)",
                "td:last-child > u",
            ),
            free = "img[src='images/tor_gold.gif']",
        ),
        login = LoginForm(
            page = "/login.php",
            submit = "/login.php",
            user = "login_username",
            password = "login_password",
            fields = mapOf("autologin" to "1"),
            selector = "form[action$='/login.php']",
            useAction = true,
        ),
    ),
    classic(
        "mazepa", "Mazepa",
        addresses = listOf("https://mazepa.to"),
        language = "uk-UA",
        access = ProviderAccess.SEMI_PRIVATE,
        categories = mapOf(
            MOVIES to "5,7,10,12,13,35,37,41,147,155,174,175",
            TV to (
                "6,8,11,14,19,20,21,30,36,38,43,44,46,47,48,49,53,75," +
                    "77,79,152,167,182,188,189"
                ),
            DOCUMENTARIES to "9,15,39,42,157",
            ANIME to "16",
            MUSIC to "29",
            AUDIO to "60,61,63,64,65,66,67,82",
            BOOKS to "86,87,88,89,90,91,92,93",
            COMICS to "85",
            AUDIOBOOKS to "84,94,95,96",
            APPS to "168,169,170,171,173,185",
            OTHER to "23",
        ),
        route = SearchRoute(
            path = "/tracker.php",
            query = "nm",
            filter = CategoryFilter.FORUM,
            paging = Paging.START,
            post = true,
            fields = forumSearchFields,
        ),
        layout = Listing(
            row = "tr[id^='tor_']",
            details = "a.genmed, a.seedmed, a.leechmed",
            stats = ListingStats(
                "a[href^='./dl.php?id=']",
                "td.seedmed",
                "td.leechmed",
                null,
                "td:last-child",
                offset = "+02:00",
            ),
        ),
        login = LoginForm(
            page = null,
            submit = "/login.php",
            user = "login_username",
            password = "login_password",
            fields = mapOf("autologin" to "1", "login" to "Увійти"),
        ),
    ),
    classic(
        "rainbowtracker", "Rainbow Tracker",
        addresses = listOf("https://gaytracker.ru"),
        language = "ru-RU",
        access = ProviderAccess.SEMI_PRIVATE,
        categories = mapOf(
            MOVIES to "3,4,5,63,64,65,66,67,78,82,88,89,90,96",
            XXX to "9,10,16,17,18,19,20,25,33,53,59,71,72,74,76,81,86,91",
            DOCUMENTARIES to "7",
            ANIME to "8",
            TV to "6,11,15,21,26,29,34,37,39,41,44,49,56,58,77,80,87",
            OTHER to "13,14,32,45,46,47,48,54,55,57,94,95",
        ),
        route = SearchRoute(
            path = "/forum/tracker.php",
            query = "nm",
            filter = CategoryFilter.FORUM,
            paging = Paging.START,
            fields = mapOf(
                "f[]" to "-1", "prev_allw" to "1", "prev_a" to "0",
                "prev_vote" to "0", "prev_gold" to "0", "prev_silver" to "0",
                "prev_dla" to "0", "prev_dlc" to "0", "prev_dld" to "0",
                "prev_dlw" to "0", "prev_my" to "0", "prev_new" to "0",
                "prev_sd" to "0", "prev_da" to "1", "prev_dc" to "0",
                "prev_df" to "1", "prev_ds" to "0", "o" to "1",
                "s" to "2", "dc" to "0", "df" to "1",
                "da" to "1", "ds" to "0", "tm" to "-1",
                "sns" to "-1", "allw" to "1",
            ),
        ),
        layout = Listing(
            row = "tbody[id^='tor_']",
            details = "a.genmed, a.seedmed",
            stats = ListingStats(
                "td:nth-child(7)",
                "td.seedmed > b, td.icemed > b",
                "td.leechmed > b",
                "td:nth-child(10)",
            ),
            free = "img[src='images/tor_gold.gif']",
        ),
        login = LoginForm(
            page = "/forum/login.php",
            submit = "/forum/login.php",
            user = "login_username",
            password = "login_password",
            fields = mapOf("autologin" to "1"),
            selector = "div.mrg_16 > table > tbody",
            useAction = true,
        ),
        ratio = 0.3,
    ),
    classic(
        "rgfootball", "RGFootball",
        addresses = listOf("https://rgfootball.net"),
        language = "ru-RU",
        access = ProviderAccess.SEMI_PRIVATE,
        categories = mapOf(
            TV to (
                "2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18,19," +
                    "20,21,22,23,24,25,26,37,38,43,44,46,47,48,49,50,51,53," +
                    "54,55,56,57,58,59,60,61,62,63,64,65,66,67,68,69,70,71," +
                    "72,74,75,76,78,79,80,82,86,87,88,89,90,91,92,95,96,97," +
                    "98,99,100,101,103,104,105,106,114,117,118,121,122,123,125,126,127,128," +
                    "129,130,131,132,133,136,137,138,139,140,141,142,143,144,145,146,147,148," +
                    "149,150,151,152,153,155,157,158,159,160,161,162,163,164,165,166,168,169," +
                    "170,171,173,174,175,176,178,179,180,181,182,183,184,185,188,189,190,191," +
                    "192,193,194,195,196,197,198,199,200,201,202,203,204,205,206,207,208,209," +
                    "210,211,212,213,214,216,217,218,219,222,223,224,225,227,229,230,231,232," +
                    "233,234,235,239,240,241,242,243,245,247,248,249,250,251,252,254,255,261," +
                    "262,273,274,275,276,277,278,279,280,281,282,283,284,285,286,287,288,289," +
                    "290,291,292,294,296,297,298,299,301,303,304,305,306,308,310,311,312,313," +
                    "315,316,318,319,320,322,323,324,325,326,327,328,329,330,331,333,335,336," +
                    "337,339,340,341,342,343,344,345,346,347,348,349,350,351,352,353,354,355," +
                    "356,358,359,360,361,362,363,364,365,366,367,368,369,371,375,376,377,378," +
                    "379,380,381,382,383,384,385,386,387,388,390,391,393,394,395,397,398,399," +
                    "400,401,402,403,405,406,407,408,409,410,411,412,414,415,416,417,418,419," +
                    "420,421,422,423,424,425,426,427,428,429,431,432,433,434,435,436,438,439," +
                    "440,441,442,443,444,445,446,447,448,449,450,451,452,453,455,456,457,458," +
                    "459,460,461,462,463,464,465,466,467,468,469,472,473,474,475,476,481,482," +
                    "483,484,485,486,487,488,489,490,491,492,494,495,496,497,498,499,500,501," +
                    "502,503,504,505,506,507,508,509,510,511,512,513,514,515,516,517,518,519," +
                    "520,521,522,523,524,525,526,527,528,529,530,531,532,533,534,535,536,537," +
                    "538,539,540,541,542,543,544,546,547,548,549,550,551,552,553,554,555,556," +
                    "557,558,559,560,561,562,563,564,565,566,567,568,569,570,571,572,573,574," +
                    "575,578,579,580,581,582,583"
                ),
        ),
        route = SearchRoute(
            path = "/tracker.php",
            query = "nm",
            filter = CategoryFilter.FORUM,
            paging = Paging.START,
            fields = mapOf(
                "f[]" to "-1", "prev_allw" to "1", "prev_a" to "0",
                "prev_not_checked" to "0", "prev_closed" to "0", "prev_d" to "0",
                "prev_not_perfect" to "0", "prev_part_perfect" to "0", "prev_fishily" to "0",
                "prev_copy" to "0", "prev_dla" to "0", "prev_dlc" to "0",
                "prev_dld" to "0", "prev_dlw" to "0", "prev_my" to "0",
                "prev_new" to "0", "prev_sd" to "0", "prev_da" to "1",
                "prev_dc" to "0", "prev_df" to "1", "prev_ds" to "0",
                "o" to "1", "s" to "2", "tm" to "-1",
            ),
        ),
        layout = Listing(
            row = "tr[id^='tor_']",
            details = "a.tLink",
            stats = ListingStats(
                "td:nth-child(6) > u",
                "td.seedmed > b",
                "td.leechmed > b",
                "td:nth-child(9)",
                "td:last-child > u",
            ),
            free = "img[src='images/tor_gold.gif']",
        ),
        login = LoginForm(
            page = "/login.php",
            submit = "/login.php",
            user = "login_username",
            password = "login_password",
            fields = mapOf("autologin" to "1", "redirect" to "index.php", "login" to "Вход"),
            selector = "form[action='./login.php']",
            useAction = true,
        ),
    ),
    classic(
        "rustorka",
        "Rustorka",
        addresses = listOf("https://rustorka.com"),
        language = "ru-RU",
        access = ProviderAccess.SEMI_PRIVATE,
        categories = mapOf(
            GAMES to (
                "73,74,75,76,77,78,80,81,82,83,84,85,86,87,89,90,91,92," +
                    "93,94,95,96,97,98,99,100,101,102,103,104,106,107,108,109,110,295," +
                    "296,298,299,300,301,302,303,305,306,307,308,393,451,464,578,619,620,636," +
                    "760,776,791,792,793,794,795,824,825,826,827,828,829,830,831,832,833,834," +
                    "835,836,837,838,839,840,1015,1016,1017,1018,1019,1020,1021,1022,1023,1024,1025,1026," +
                    "1027,1028,1029,1030,1032,1087,1090,1091,1099,1138,1143,1149,1260,1262,1267,1268,1269,1270," +
                    "1271,1272,1273,1274,1275,1276,1277,1278,1279,1280,1281,1282,1283,1285,1318,1319,1320,1321," +
                    "1322,1323,1324,1325,1326,1327,1328,1329,1330,1331,1332,1333,1334,1353,1354,1398,1399,1412," +
                    "1413,1788,1897,1946,1947,1948,1949,1950,1951,1952,1953,1954,1955,1984,1985,1986,1987,1988," +
                    "1989,1990,1991,1992,1993,1994,1995,1998,1999,2001,2002,2003,2004,2005,2006,2007,2008,2009," +
                    "2012,2015,2016,2017,2018,2019,2024,2025,2026,2027,2028,2030,2031,2032,2033,2038,2039,2040," +
                    "2041,2042,2044,2045,2046,2047"
                ),
            MOVIES to (
                "18,20,21,22,23,24,25,26,27,29,30,31,32,33,36,37,44,48," +
                    "49,50,452,579,580,581,582,584,585,586,587,588,589,591,592,593,594,595," +
                    "596,597,599,600,602,603,604,605,606,607,608,609,610,611,612,613,614,616," +
                    "790,854,1116,1117,1118,1120,1121,1122,1123,1124,1125,1126,1127,1128,1129,1130,1131,1132," +
                    "1133,1397,1401,1402,1403,1405,1406,1407,1408,1410,1411,1786,1809,1817,1822,1825,1826,1827," +
                    "1828,1829,1830,1831,1958,1959,1974,1976,1977,1978,1979,1980,1982,1983,2000"
                ),
            TV to (
                "1841,1842,1843,1844,1845,1846,1847,1848,1849,1850,1851,1852,1853,1854,1855,1856,1857,1858," +
                    "1859,1860,1861,1862,1863,1864,1865,1866,1867,1871,1872,1873,1874,1875,1876,1877,2055,2056," +
                    "2057,2058,2059"
                ),
            ANIME to "314,642,653,659,660,661,662,1879,1880,1881,1882,1883,1890,1891,1892,1893",
            DOCUMENTARIES to
                (
                    "1918,1919,1920,1921,1922,1923,1924,1925,1927,1928,1929,1930,1931,1932,1933,1934,1935,1936," +
                        "1937,1938,1939,1940,1941,1942,1943"
                    ),
            OTHER to (
                "240,241,242,243,244,245,246,247,248,249,250,251,252,253,324,325,326,327," +
                    "328,329,386,387,388,855,1288,1289,1297,1299,1300,1302,1303,1304,1305,1306,1307,1308," +
                    "1375,1376,1377,1810,1811,1812,1813,1814,1815,1944"
                ),
            AUDIO to (
                "471,473,474,475,476,478,479,480,481,482,483,484,485,486,487,488,489,490," +
                    "491,492,494,495,496,505,506,507,508,509,510,511,512,513,516,517,518,519," +
                    "520,521,522,523,524,525,526,527,528,529,530,532,533,535,536,537,538,539," +
                    "540,541,542,543,544,545,546,547,548,549,550,551,553,668,669,671,674,677," +
                    "678,679,683,684,687,688,689,690,691,692,694,696,697,699,700,702,704,705," +
                    "708,709,710,711,712,713,714,715,716,728,730,731,732,733,734,735,738,739," +
                    "740,741,763,767,769,770,788,789,1031,1148,1158,1159,1160,1265"
                ),
            BOOKS to (
                "334,337,338,341,348,761,815,817,1209,1210,1211,1212,1215,1218,1219,1221,1223,1224," +
                    "1316,1357,1437,1440,1441,1442,1443,1444,1445,1446,1447,1448,1449,1450,1451,1452,1453,1454," +
                    "1455,1456,1457,1458,1459,1460,1461,1462,1463,1464,1465,1466,1467,1468,1469,1470,1471,1472," +
                    "1473,1474,1475,1476,1477,1478,1479,1480,1481,1482,1483,1484,1485,1486,1487,1488,1489,1490," +
                    "1772,1773,1774,1775,1776,1780,1781,1782,1783,1784,1785"
                ),
            AUDIOBOOKS to "343,344,345,346,818,819,820,821,1140,1142,1438,1908",
            APPS to (
                "349,350,351,352,353,354,355,356,363,364,365,366,367,368,369,370,371,372," +
                    "373,374,375,376,377,378,379,380,381,385,460,762,1070,1071,1072,1073,1074,1075," +
                    "1166,1167,1168,1170,1172,1173,1174,1175,1176,1177,1178,1179,1180,1181,1182,1186,1187,1188," +
                    "1202,1203,1205,1206,1427,1428,1429,1430,1431,1432,1433,1906,1910,1911,1912,1913,1914,1915," +
                    "1916,2054"
                ),
        ),
        route = SearchRoute(
            path = "/forum/tracker.php",
            query = "nm",
            filter = CategoryFilter.FORUM,
            paging = Paging.START,
            charset = LegacyCharset.CYRILLIC,
            fields = mapOf(
                "f[]" to "-1", "prev_allw" to "0", "prev_a" to "0",
                "prev_dla" to "0", "prev_dlc" to "0", "prev_dld" to "0",
                "prev_dlw" to "0", "prev_my" to "0", "prev_new" to "0",
                "prev_sd" to "0", "prev_da" to "1", "prev_dc" to "0",
                "prev_df" to "1", "prev_ds" to "0", "prev_snotd" to "0",
                "prev_not_checked" to "0", "prev_closed" to "0", "prev_d" to "0",
                "prev_not_perfect" to "0", "prev_part_perfect" to "0", "prev_fishily" to "0",
                "prev_copy" to "0", "prev_temp" to "0", "prev_pogl" to "0",
                "prev_mod" to "0", "prev_gold" to "0", "prev_silver" to "0",
                "o" to "1", "s" to "2", "dc" to "0",
                "df" to "1", "da" to "1", "ds" to "0",
                "tm" to "-1", "sns" to "-1", "srg" to "-1",
                "allw" to "0",
            ),
            cookie = "godbayadblock=godbayadblock",
        ),
        layout = Listing(
            row = "tr[id^='tor_']",
            details = "a[href*='viewtopic.php?t=']",
            stats = ListingStats(
                "td:nth-child(7) > u",
                "td.seedmed > b",
                "td.leechmed > b",
                "td:nth-child(10)",
                "td:last-child > u",
            ),
            free = "img[src='images/tor_gold.gif']",
        ),
    ),
    classic(
        "tapochek", "Tapochek",
        addresses = listOf("https://tapochek.net"),
        language = "ru-RU",
        categories = mapOf(
            GAMES to (
                "2,9,14,18,19,24,25,29,35,40,41,42,43,46,69,70,78,86," +
                    "87,88,89,102,103,104,105,115,116,148,178,349,350,351,352,381,382,390," +
                    "435,612,614,646,689,690,696,818,853,885,899,900,904,910,911,912,968,973," +
                    "978"
                ),
            MOVIES to "122,123,124,128,131,133,430,431,703,869,963,964,974",
            TV to "135,160,202,274,303,321,324,325,328,330,639,886,979,982,986",
            DOCUMENTARIES to "162",
            ANIME to "95,106,660,680,681,682,684,693,697,988",
            AUDIO to (
                "396,450,456,462,468,470,476,482,483,484,485,491,495,503,504,505,509,510," +
                    "511,512,513,514,515,534,535,539,542,546,547"
                ),
            MUSIC to "469,472,477,479,489",
            APPS to (
                "227,230,231,232,236,237,239,240,241,242,243,244,245,246,247,248,249,250," +
                    "251,257,258,259,260,261,262,263,264,265,278,280,281,282,283,285,286,287," +
                    "290,409,593,594,595,607,623,624,625,701,905,906,969,970"
                ),
            BOOKS to (
                "713,714,715,716,717,718,719,721,722,723,724,725,727,728,738,739,741,763," +
                    "836,837,838,839,840,841,842,843,844,845,846"
                ),
            OTHER to "378,644",
        ),
        route = SearchRoute(
            path = "/tracker.php",
            query = "nm",
            filter = CategoryFilter.FORUM,
            paging = Paging.START,
            fields = mapOf("f[]" to "-1", "o" to "1", "s" to "2", "tm" to "-1", "sns" to "-1"),
            cookie = "tapochek_april_2026=1",
        ),
        layout = Listing(
            row = "tr[id^='tor_']",
            details = "a.genmed, a.seedmed",
            stats = ListingStats("td:nth-child(6)", "td.seedmed", "td.leechmed", "td:nth-child(9)", "td:last-child"),
            free = "img[src='images/tor_gold.gif']",
        ),
        login = LoginForm(
            page = "/login.php",
            submit = "/login.php",
            user = "login_username",
            password = "login_password",
            fields = mapOf("autologin" to "1", "redirect" to "index.php"),
            selector = "form[action$='/login.php']",
            useAction = true,
        ),
        ratio = 0.5,
    ),
    classic(
        "tormac",
        "Tormac",
        addresses = listOf("https://tormac.org"),
        language = "ru-RU",
        categories = mapOf(
            APPS to "2,3,4,5,6,7,8,9,10,23,32,33,46,63,64,91,95,97",
            BOOKS to "30",
            OTHER to "31,55,56,103,104",
            AUDIOBOOKS to "36",
            MUSIC to "34,35,40,44,101,102",
            MOVIES to "37,38,42",
            TV to "39,41,43,92,94,98",
            ANIME to "93,99",
            DOCUMENTARIES to "100",
        ),
        route = SearchRoute(
            path = "/tracker",
            query = "nm",
            filter = CategoryFilter.FORUM,
            paging = Paging.START,
            charset = LegacyCharset.CYRILLIC,
            fields = mapOf(
                "f[]" to "-1",
                "prev_my" to "0",
                "prev_new" to "0",
                "prev_oop" to "0",
                "prev_sg" to "1",
                "o" to "1",
                "s" to "2",
                "tm" to "-1",
            ),
            cookie = "tr_simple=0",
        ),
        layout = Listing(
            row = "tr",
            details = "a.hl-tags",
            stats = ListingStats(
                "td.tor-size > u",
                "title:Сиды",
                "td.leechmed > b",
                "td:nth-child(9)",
                "title:Добавлен",
            ),
            free = "img[src$='default/images/tor_gold.gif']",
        ),
        ratio = 0.31,
    ),
    classic(
        "uatorrent", "UATorrent",
        addresses = listOf("https://uator.to"),
        language = "uk-UA",
        access = ProviderAccess.SEMI_PRIVATE,
        categories = mapOf(
            MOVIES to "5,7,10,12,13,35,37,41,147,155,174,175",
            TV to "6,8,11,14,30,36,38,43,44,152",
            DOCUMENTARIES to "9,15,39,42,157",
            ANIME to "16",
            MUSIC to "29",
            OTHER to "23",
        ),
        route = SearchRoute(
            path = "/tracker",
            query = "nm",
            filter = CategoryFilter.FORUM,
            paging = Paging.START,
            fields = forumSearchFields,
        ),
        layout = Listing(
            row = "div[id^=tor_]",
            details = "a.genmed, a.seedmed, a.leechmed",
            stats = ListingStats(
                "span.size-col",
                "span.pill-seed",
                "span.pill-leech",
                null,
                "span.added-date",
                offset = "+02:00",
            ),
        ),
        login = LoginForm(
            page = "/login",
            submit = "/login",
            user = "login_username",
            password = "login_password",
            fields = mapOf("autologin" to "1", "login" to "Увійти", "redirect" to "/"),
            selector = "form[action='/login']",
            useAction = true,
        ),
    ),
    classic(
        "uztracker", "UzTracker",
        addresses = listOf("https://uztracker.me"),
        language = "ru-RU",
        legacyHosts = setOf("uztracker.net"),
        access = ProviderAccess.SEMI_PRIVATE,
        categories = mapOf(
            OTHER to "163,178,179,180,181,182,183,184,185,186,192,205,206,207,209,449,509",
            MOVIES to (
                "3,5,6,7,8,10,11,12,13,14,16,24,25,30,32,33,189,190," +
                    "215,223,242,344,349,361,362,364,366,430,463,512,513,514,515,516,517"
                ),
            TV to (
                "36,37,39,41,45,46,48,49,51,54,56,58,59,60,61,97,98,99," +
                    "100,187,188,313,333,398,403,410,411,412,418,419,420,421,422,423,427,428," +
                    "429,460,461,462,481,482,483,484,485,486,487,488,489,490,491,492,493,499," +
                    "500,501,502,503,504,505,510"
                ),
            DOCUMENTARIES to "467,468,469,470,471,472,473,474,475,476,477,478,479,480,518",
            ANIME to "345,346,347,348,365",
            AUDIO to "324,325,326,330,331,451,452,453,454,455,466,508",
            BOOKS to (
                "166,173,314,350,351,352,353,354,355,356,357,358,359,360,434,435,436,437," +
                    "438,439,440,441,442,456,507,519,520,521,522"
                ),
            MUSIC to (
                "122,124,125,126,128,129,131,132,133,138,139,141,142,154,156,157,158,159," +
                    "160,161,201,202,203,211,212,213,214,216,217,218,219,220,221,225,226,227," +
                    "228,229,230,231,234,235,236,237,238,239,241,244,245,292,294,295,296,297," +
                    "298,299,300,301,302,303,308,309,310,311,312,315,318,334,338,339,340,343," +
                    "394,450,498"
                ),
            AUDIOBOOKS to "167,174,175,176,210,232,233,319,335,337,464",
            GAMES to (
                "105,106,107,108,109,110,111,112,113,114,115,116,117,118,119,120,289,304," +
                    "305,306,307,336,402,414,415,416,417,431"
                ),
            APPS to (
                "76,77,78,79,80,81,82,83,86,88,89,91,92,93,94,250,251,252," +
                    "253,254,256,257,258,259,260,261,262,263,264,265,266,267,268,269,270,271," +
                    "272,273,274,275,276,277,278,279,281,282,283,284,286,287,288,316,332,367," +
                    "368,369,370,373,374,375,376,379,380,382,383,386,387,389,390,392,393,426," +
                    "457"
                ),
        ),
        route = SearchRoute(
            path = "/tracker",
            query = "nm",
            filter = CategoryFilter.FORUM,
            paging = Paging.START,
            fields = mapOf(
                "f[]" to "-1", "prev_allw" to "1", "prev_a" to "0",
                "prev_dla" to "0", "prev_dlc" to "0", "prev_dld" to "0",
                "prev_dlw" to "0", "prev_my" to "0", "prev_new" to "0",
                "prev_sd" to "0", "prev_da" to "1", "prev_dc" to "0",
                "prev_df" to "1", "prev_ds" to "0", "prev_tor_type" to "0",
                "o" to "1", "s" to "2", "tm" to "-1",
                "sns" to "-1", "srg" to "-1", "dc" to "0",
                "df" to "1", "da" to "1", "ds" to "0",
                "allw" to "0",
            ),
        ),
        layout = Listing(
            row = "tr",
            details = "a.tLink",
            stats = ListingStats(
                "td:nth-child(6) > u",
                "td.seedmed > b",
                "td.leechmed > b",
                "td:nth-child(9) p.med",
                "td:last-child > u",
            ),
            free = "img[src='images/tor_gold.gif']",
        ),
        login = LoginForm(
            page = "/login",
            submit = "/login",
            user = "login_username",
            password = "login_password",
            fields = mapOf("autologin" to "1", "redirect" to "/", "login" to "Вход"),
            selector = "form[action='/login']",
            useAction = true,
        ),
    ),
)
