const fileInput=document.getElementById("fileInput");
const dropZone=document.getElementById("dropZone");
const fileInfo=document.getElementById("fileInfo");
const fileName=document.getElementById("fileName");
const fileSize=document.getElementById("fileSize");
const removeFile=document.getElementById("removeFile");
const extractBtn=document.getElementById("extractBtn");
const progress=document.getElementById("progress");
const errorBox=document.getElementById("error");
let selectedFile=null;
function formatSize(bytes){if(bytes<1024)return bytes+" B";if(bytes<1024*1024)return (bytes/1024).toFixed(1)+" KB";return (bytes/1024/1024).toFixed(1)+" MB";}
function selectFile(file){if(!file)return;selectedFile=file;fileName.textContent=file.name;fileSize.textContent=formatSize(file.size);fileInfo.classList.remove("hidden");dropZone.classList.add("hidden");extractBtn.disabled=false;errorBox.classList.add("hidden");}
function clearFile(){selectedFile=null;fileInput.value="";fileInfo.classList.add("hidden");dropZone.classList.remove("hidden");extractBtn.disabled=true;progress.classList.add("hidden");errorBox.classList.add("hidden");}
fileInput.addEventListener("change",()=>selectFile(fileInput.files[0]));removeFile.addEventListener("click",clearFile);
["dragenter","dragover"].forEach(e=>dropZone.addEventListener(e,event=>{event.preventDefault();dropZone.classList.add("drag")}));
["dragleave","drop"].forEach(e=>dropZone.addEventListener(e,event=>{event.preventDefault();dropZone.classList.remove("drag")}));
dropZone.addEventListener("drop",event=>selectFile(event.dataTransfer.files[0]));
extractBtn.addEventListener("click",async()=>{if(!selectedFile)return;errorBox.classList.add("hidden");progress.classList.remove("hidden");extractBtn.disabled=true;const form=new FormData();form.append("file",selectedFile);form.append("target_language","en");try{const response=await fetch("/api/extract",{method:"POST",body:form});if(!response.ok){let message="Could not create subtitles.";try{const data=await response.json();message=data.detail||message;}catch{}throw new Error(message);}const blob=await response.blob();const disposition=response.headers.get("Content-Disposition")||"";const match=disposition.match(/filename="?([^";]+)"?/i);const outputName=match?match[1]:selectedFile.name.replace(/\.[^.]+$/,"" )+".en.srt";const url=URL.createObjectURL(blob);const link=document.createElement("a");link.href=url;link.download=outputName;document.body.appendChild(link);link.click();link.remove();setTimeout(()=>URL.revokeObjectURL(url),30000);}catch(err){errorBox.textContent=err.message||"Unexpected error during extraction.";errorBox.classList.remove("hidden");}finally{progress.classList.add("hidden");extractBtn.disabled=!selectedFile;}});
