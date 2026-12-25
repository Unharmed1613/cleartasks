package eu.cleartasks.app.core.shopping

class ChineseGoodsTest : GoodsListTest(
    language = "zh",
    quantified = mapOf(
        "6个苹果" to "苹果",
        "2瓶牛奶" to "牛奶",
        "500克面粉" to "面粉",
        "1.5公斤土豆" to "土豆",
        "3罐可乐" to "可乐",
        "1袋大米" to "大米",
        "1把香菜" to "香菜",
        "12个鸡蛋" to "鸡蛋",
        "鸡蛋12个" to "鸡蛋",
        "黄油250克" to "黄油",
        "2 盒 酸奶" to "酸奶",
        "4片火腿" to "火腿",
        "3卷厨房纸" to "厨房纸",
        "1箱啤酒" to "啤酒",
        "2斤排骨" to "排骨",
        "1打雞蛋" to "雞蛋",
        "2條巧克力" to "巧克力",
        "3包餅乾" to "餅乾",
        "2顆高麗菜" to "高麗菜",
        "1條牙膏" to "牙膏",
        "500 g 牛肉" to "牛肉",
    ),
    unknown = listOf(
        "雨伞", "鲜花", "邮票", "袜子", "报纸", "灯泡", "给奶奶的礼物", "书", "螺丝", "鞋带", "充电器", "雨傘", "襪子", "螺絲",
    ),
)
