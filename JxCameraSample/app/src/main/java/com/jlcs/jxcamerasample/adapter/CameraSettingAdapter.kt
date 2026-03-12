package com.jlcs.jxcamerasample.adapter

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import com.jlcs.jxcamerasample.databinding.ItemSettingBinding

class CameraSettingAdapter constructor(context: Context) : AppAdapter<Map<String, Any>>(context) {

    var language = "Chinese"
    var dictList: List<Map<String, String>>? = null
    var settingMap: Map<String, Any?>? = null

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemSettingBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ViewHolder(binding)
    }

    inner class ViewHolder(private val binding: ItemSettingBinding) : AppViewHolder(binding.root) {
        override fun onBindView(position: Int) {
            val menuMap = getItem(position)
            var titleText = menuMap["Caption"] as String
            if (menuMap["Caption Trans Idx"] != null){
                val menuCaptionTransIdx = menuMap["Caption Trans Idx"] as Int
                dictList?.get(menuCaptionTransIdx)?.get(language)?.let {
                    titleText = it
                }
            }
            binding.titleTv.text = titleText
            val menuUiType = menuMap["ui type"] as Int
            val menuGetCmd = menuMap["get cmd"]
            val menuSetCmd = menuMap["set cmd"]
            val list = menuMap["item"]
            println("SettingAdapter Item Caption= " + menuMap.get("Caption"))
            if (menuUiType == 0) {
                if (list != null && menuGetCmd != null) {
                    list as List<Map<String, Any>>
                    var isSwitch = false
                    var isSetCmd = false
                    var isUiType = false
                    var uiType = 0
                    var uiTypeIndex = 0
                    list.forEachIndexed { index, item ->
                        if (item["Caption"].toString() == "On" || item["Caption"].toString() == "Off" || item["Caption"].toString() == "Yes" || item["Caption"].toString() == "No") {
                            isSwitch = true
                        }
                        if (item.containsKey("set cmd")) {
                            isSetCmd = true
                        }
                        if (item.containsKey("ui type")) {
                            isUiType = true
                            uiType = item["ui type"] as Int
                            uiTypeIndex = index
                        }
                    }
                    if (list.size == 2 && isSwitch) {
                        if (isUiType || isSetCmd) {
                            binding.switchSt.visibility = View.GONE
                            if (settingMap?.containsKey(menuGetCmd) == true) {
                                var index = settingMap?.get(menuGetCmd) as Int
                                if (index >= list.size) {
                                    index = 1
                                }
                                val item = list[index]
                                val captionTransIdx = item["Caption Trans Idx"] as Int
                                binding.descTv.text = dictList?.get(captionTransIdx)?.get(language)
                                binding.descTv.visibility = View.VISIBLE
                            }else{
                                binding.descTv.visibility = View.GONE
                            }
                        } else {
                            if (settingMap?.containsKey(menuGetCmd) == true) {
                                val index = settingMap?.get(menuGetCmd) as Int
                                val item = list[index]
                                val caption = item["Caption"] as String
                                binding.switchSt.isChecked = caption == "On"
                                binding.switchSt.visibility = View.VISIBLE
                                binding.descTv.visibility = View.GONE
                            }else{
                                binding.switchSt.visibility = View.GONE
                                binding.descTv.visibility = View.GONE
                            }
                        }
                    } else {
                        binding.switchSt.visibility = View.GONE
                        if (settingMap?.containsKey(menuGetCmd) == true) {
                            var index = settingMap?.get(menuGetCmd) as Int
                            if (index >= list.size) {
                                index = 0
                            }
                            val item = list[index]
                            var text = item["Caption"] as String
                            if (item["Caption Trans Idx"] != null){
                                val captionTransIdx = item["Caption Trans Idx"] as Int
                                dictList?.get(captionTransIdx)?.get(language)?.let {
                                    text = it
                                }
                            }
                            binding.descTv.text = text
                            binding.descTv.visibility = View.VISIBLE
                        } else {
                            binding.descTv.visibility = View.GONE
                        }
                    }
                } else {
                    binding.switchSt.visibility = View.GONE
                    binding.descTv.visibility = View.GONE
                }
            } else if (menuUiType == 6) {
                if (list != null && menuGetCmd != null) {
                    list as List<Map<String, Any>>
                    menuGetCmd as String
                    binding.switchSt.visibility = View.GONE
                    if (settingMap?.containsKey(menuGetCmd) == true) {
                        var index = settingMap?.get(menuGetCmd) as Int
                        if (index >= list.size){
                            index = 0
                        }
                        val item = list[index]
                        val number = item["Number"] as Int
                        val captionTransIdx = item["Caption Trans Idx"] as Int
                        binding.descTv.text =
                            "$number${dictList?.get(captionTransIdx)?.get(language)}"
                        binding.descTv.visibility = View.VISIBLE
                    } else {
                        binding.descTv.visibility = View.GONE
                    }
                } else {
                    binding.switchSt.visibility = View.GONE
                    binding.descTv.visibility = View.GONE
                }
            } else {
                binding.switchSt.visibility = View.GONE
                if (menuGetCmd != null) {
                    if (settingMap?.containsKey(menuGetCmd) == true) {
                        val value = settingMap?.get(menuGetCmd)
                        binding.descTv.text = value.toString()
                        binding.descTv.visibility = View.VISIBLE
                    } else {
                        binding.descTv.visibility = View.GONE
                    }
                } else {
                    binding.descTv.visibility = View.GONE
                }
            }
        }
    }
}