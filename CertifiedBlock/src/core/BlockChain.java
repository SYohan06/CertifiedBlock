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

    public static int DIFICULTY = 3;

    public static final String FILENAME = "blockchain.bc";

    /**
     * Lock partilhado por todas as instâncias: só um addData de cada vez.
     */
    private static final Object LOCK = new Object();

    ArrayList<Block> chain = new ArrayList<>();

    public BlockChain() throws IOException {
        if (!new File(FILENAME).exists()) {
            reset();           // primeira utilização
            return;
        }
        chain = lerFicheiro();
    }

    /**
     * Lê a cadeia do ficheiro. Lança IOException se existir mas não se
     * conseguir ler.
     */
    private static ArrayList<Block> lerFicheiro() throws IOException {
        try (ObjectInputStream in = new ObjectInputStream(new FileInputStream(FILENAME))) {
            return (ArrayList<Block>) in.readObject();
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
        synchronized (LOCK) {
            // outro addData pode ter gravado entretanto: partir sempre da cadeia mais recente
            if (new File(FILENAME).exists()) {
                chain = lerFicheiro();
            }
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
                chain.remove(b);
                tmp.delete();
                throw e;
            }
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
}
