//::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::: 
//::                                                                         ::
//::     Antonio Manuel Rodrigues Manso                                      ::
//::                                                                         ::
//::     I N S T I T U T O    P O L I T E C N I C O   D E   T O M A R        ::
//::     Escola Superior de Tecnologia de Tomar                              ::
//::     e-mail: manso@ipt.pt                                                ::
//::     url   : http://orion.ipt.pt/~manso                                  ::
//::                                                                         ::
//::     This software was build with the purpose of investigate and         ::
//::     learning.                                                           ::
//::                                                                         ::
//::                                                               (c)2026   ::
//:::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
 //////////////////////////////////////////////////////////////////////////////

package core;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.PrivateKey;
import java.util.ArrayList;
import templarCoin.core.Transaction;
import utils.SecurityUtils;

/**
 * Created on 07/10/2026, 17:45:54
 *
 * @author manso - computer
 */
public class BlockChain {
    
    public static  int DIFICULTY = 3;

    public static final String FILENAME = "blockchain.bc";

    ArrayList<Block> chain = new ArrayList<>();

        public BlockChain() throws IOException {
        File ficheiro = new File(FILENAME);

        // primeira utilização: ainda não existe cadeia, cria a nova
        if (!ficheiro.exists()) {
            reset();
            return;
        }

        // o ficheiro existe: se não se conseguir ler, NÃO apagar nada
        try (ObjectInputStream in = new ObjectInputStream(new FileInputStream(FILENAME))) {
            chain = (ArrayList<Block>) in.readObject();
        } catch (Exception e) {
            throw new IOException("Não foi possível ler a blockchain (" + FILENAME + "): "
                    + e.getMessage(), e);
        }
    }

    public void reset() {
        try {
            //creates new blockchain
            String prev = "000000";
            PrivateKey priv = SecurityUtils.loadPrivateKey("MASTER", "123qwe");
            Transaction genesis = new Transaction("MASTER", "System", 1000, priv);
            System.out.println("Genesis " + genesis.toString());
            String data = genesis.toBase64();     
            int nonce = MinerPOW.getNonceP(prev + data + DIFICULTY, DIFICULTY);
            String current = utils.SecurityUtils.getHash(prev + data + DIFICULTY + nonce);                        
            Block b = new Block(prev, data, nonce, DIFICULTY, current);
            chain.add(b);
        } catch (Exception ex) {     
        }
    }

        public void addData(String data) throws IOException {
        String prev = chain.getLast().getCurrentHash();
        int nonce = MinerPOW.getNonceP(prev + data + DIFICULTY, DIFICULTY);
        String current = utils.SecurityUtils.getHash(prev + data + DIFICULTY + nonce);
        Block b = new Block(prev, data, nonce, DIFICULTY, current);
        chain.add(b);
        // grava num ficheiro temporário e só depois substitui o original
        File tmp = new File(FILENAME + ".tmp");
        try {
            try (ObjectOutputStream out = new ObjectOutputStream(new FileOutputStream(tmp))) {
                out.writeObject(chain);
            }
            Files.move(tmp.toPath(), Path.of(FILENAME), StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            chain.remove(b);   // desfaz: a cadeia em memória volta ao que estava
            tmp.delete();      // não deixa lixo
            throw e;           // e avisa quem chamou
        }
    }

    public Block getLastBlock() {
        return chain.getLast();
    }

    public String toString() {
        StringBuilder txt = new StringBuilder();
        for (Block block : chain) {
            txt.append("\n").append(block.toString());
        }
        return txt.toString();
    }

    public ArrayList<Block> getChain() {
        return chain;
    }

    //::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::::
    private static final long serialVersionUID = 202610071745L;
    //:::::::::::::::::::::::::::  Copyright(c) M@nso  2026  :::::::::::::::::::


///////////////////////////////////////////////////////////////////////////
}
