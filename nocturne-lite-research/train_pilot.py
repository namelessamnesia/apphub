import os,sys,time,argparse,pathlib,torch
import lightning.pytorch as L
from lightning.pytorch.callbacks import Callback,ModelCheckpoint
from piper_tts.train.checkpoint import allow_checkpoint_paths
from piper_tts.train.vits.dataset import VitsDataModule
from piper_tts.train.vits.lightning import VitsModel
class Timing(Callback):
 def on_train_batch_start(self,trainer,module,batch,batch_idx):self.t=time.monotonic()
 def on_train_batch_end(self,trainer,module,outputs,batch,batch_idx):
  if batch_idx<5 or trainer.global_step%20==0:
   print('BATCH',trainer.global_step,'sec',round(time.monotonic()-self.t,2),flush=True)
def main():
 ap=argparse.ArgumentParser()
 ap.add_argument('--metadata',required=True,type=pathlib.Path);ap.add_argument('--audio',required=True,type=pathlib.Path);ap.add_argument('--out',required=True,type=pathlib.Path)
 ap.add_argument('--base',default='lite/base/denis.ckpt');ap.add_argument('--steps',type=int,default=6);ap.add_argument('--batch',type=int,default=2)
 ap.add_argument('--threads',type=int,default=3);ap.add_argument('--smoke',action='store_true')
 ap.add_argument('--lr',type=float,default=.00015);ap.add_argument('--mrd',type=int,default=1);ap.add_argument('--freeze-text',action='store_true')
 args=ap.parse_args();args.out.mkdir(parents=True,exist_ok=True)
 torch.set_num_threads(args.threads);torch.set_num_interop_threads(1);L.seed_everything(20261229,workers=True);allow_checkpoint_paths()
 data=VitsDataModule(csv_path=args.metadata,cache_dir=args.out/'cache',espeak_voice='ru',config_path=args.out/'config.json',
     voice_name='nosferatu-lite',audio_dir=args.audio,sample_rate=22050,num_symbols=256,num_speakers=1,batch_size=args.batch,
     validation_split=.1,num_test_examples=1,num_workers=0,trim_silence=False,phonemes_path='lite/base/phonemes.json',length_bucketing=True)
 model=VitsModel(batch_size=args.batch,sample_rate=22050,num_symbols=256,num_speakers=1,warmstart_ckpt=args.base,
     use_mrd=bool(args.mrd),mos_metric=None,learning_rate=args.lr,learning_rate_d=args.lr*.5,lr_final_ratio=0.5)
 if args.freeze_text:
  for component in (model.model_g.enc_p,model.model_g.dp):
   for param in component.parameters():param.requires_grad_(False)
  print('Frozen pretrained phonetic encoder and duration predictor',flush=True)
 callbacks=[Timing()]
 if not args.smoke:callbacks.append(ModelCheckpoint(dirpath=args.out,filename='step-{step}',save_top_k=-1,every_n_train_steps=max(20,args.steps//2),save_weights_only=True,save_last=True))
 trainer=L.Trainer(accelerator='cpu',devices=1,max_steps=args.steps,max_epochs=500,
  limit_train_batches=3 if args.smoke else 1.0,limit_val_batches=0 if args.smoke else 1.0,
  enable_checkpointing=not args.smoke,logger=False,enable_progress_bar=False,callbacks=callbacks,
  num_sanity_val_steps=0,default_root_dir=args.out,log_every_n_steps=2)
 trainer.fit(model,datamodule=data)
 print('FINISHED',trainer.global_step,flush=True)
 if not args.smoke:
  trainer.save_checkpoint(args.out/'final.ckpt',weights_only=True)
if __name__=='__main__':main()
